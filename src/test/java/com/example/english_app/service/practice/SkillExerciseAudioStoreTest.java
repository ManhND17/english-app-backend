package com.example.english_app.service.practice;

import com.example.english_app.dto.response.practice.ExerciseContentValidationResponse;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.ExerciseStatus;
import com.example.english_app.entity.enums.PracticeSkill;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.practice.SkillExercise;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.practice.SkillExerciseItemRepository;
import com.example.english_app.repository.practice.SkillExerciseRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.storage.StoredFileStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SkillExerciseAudioStoreTest {

    @Mock
    private SkillExerciseRepository exerciseRepository;
    @Mock
    private SkillExerciseItemRepository itemRepository;
    @Mock
    private ExerciseContentValidator contentValidator;
    @Mock
    private StoredFileStore storedFileStore;
    @Mock
    private SkillExerciseEditorAccess editorAccess;

    private SkillExerciseAudioStore store;

    @BeforeEach
    void setUp() {
        store = new SkillExerciseAudioStore(
                exerciseRepository, itemRepository, contentValidator, storedFileStore, editorAccess);
    }

    @Test
    void validatesDraftBeforeProviderWork() {
        SkillExercise exercise = listeningDraft();
        when(exerciseRepository.findDetailedById(9L)).thenReturn(Optional.of(exercise));
        when(itemRepository.findAllByExerciseIdOrderByPositionAsc(9L)).thenReturn(List.of());
        when(contentValidator.validate(any(), anyList(), any())).thenReturn(
                new ExerciseContentValidationResponse(true, List.of(), List.of()));

        SkillExerciseAudioStore.AudioSource source = store.loadSource(9L);

        assertThat(source.exerciseId()).isEqualTo(9L);
        assertThat(source.transcript()).isEqualTo("original transcript");
    }

    @Test
    void loadSourceWithExplicitActorAuthorizesOwnDraftWithoutSecurityContext() {
        User teacher = User.builder().id(22L).role(Role.TEACHER).build();
        SkillExercise exercise = listeningDraft();
        exercise.setCreatedBy(teacher);
        SkillExerciseAudioStore realAccessStore = new SkillExerciseAudioStore(
                exerciseRepository,
                itemRepository,
                contentValidator,
                storedFileStore,
                new SkillExerciseEditorAccess(mock(UserRepository.class)));
        when(exerciseRepository.findDetailedById(9L)).thenReturn(Optional.of(exercise));
        when(itemRepository.findAllByExerciseIdOrderByPositionAsc(9L)).thenReturn(List.of());
        when(contentValidator.validate(any(), anyList(), any())).thenReturn(
                new ExerciseContentValidationResponse(true, List.of(), List.of()));

        SkillExerciseAudioStore.AudioSource source = realAccessStore.loadSource(9L, teacher);

        assertThat(source.exerciseId()).isEqualTo(9L);
        assertThat(source.transcript()).isEqualTo("original transcript");
    }

    @Test
    void loadSourceWithExplicitActorRejectsForeignDraftForTeacher() {
        User owner = User.builder().id(22L).role(Role.TEACHER).build();
        User otherTeacher = User.builder().id(99L).role(Role.TEACHER).build();
        SkillExercise exercise = listeningDraft();
        exercise.setCreatedBy(owner);
        SkillExerciseAudioStore realAccessStore = new SkillExerciseAudioStore(
                exerciseRepository,
                itemRepository,
                contentValidator,
                storedFileStore,
                new SkillExerciseEditorAccess(mock(UserRepository.class)));
        when(exerciseRepository.findDetailedById(9L)).thenReturn(Optional.of(exercise));

        assertThatThrownBy(() -> realAccessStore.loadSource(9L, otherTeacher))
                .isInstanceOfSatisfying(AppException.class,
                        exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));

        verify(itemRepository, never()).findAllByExerciseIdOrderByPositionAsc(any());
    }

    @Test
    void loadSourceWithNullActorThrowsUnauthorized() {
        SkillExercise exercise = listeningDraft();
        SkillExerciseAudioStore realAccessStore = new SkillExerciseAudioStore(
                exerciseRepository,
                itemRepository,
                contentValidator,
                storedFileStore,
                new SkillExerciseEditorAccess(mock(UserRepository.class)));
        when(exerciseRepository.findDetailedById(9L)).thenReturn(Optional.of(exercise));

        assertThatThrownBy(() -> realAccessStore.loadSource(9L, null))
                .isInstanceOfSatisfying(AppException.class,
                        exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.UNAUTHORIZED));
    }

    @Test
    void attachReplacesAudioAndQueuesPreviousFileInSameTransaction() {
        SkillExercise exercise = listeningDraft();
        exercise.setAudioUrl("https://cdn/old.mp3");
        exercise.setAudioDurationSeconds((short) 40);
        when(exerciseRepository.findByIdForUpdate(9L)).thenReturn(Optional.of(exercise));
        when(exerciseRepository.saveAndFlush(exercise)).thenReturn(exercise);

        store.attach(9L, "original transcript", "https://cdn/new.mp3", (short) 45);

        assertThat(exercise.getAudioUrl()).isEqualTo("https://cdn/new.mp3");
        assertThat(exercise.getAudioDurationSeconds()).isEqualTo((short) 45);
        verify(storedFileStore).queueDeletionByUrl("https://cdn/old.mp3");
    }

    @Test
    void staleTranscriptCannotReceiveGeneratedAudio() {
        SkillExercise exercise = listeningDraft();
        exercise.setTranscript("edited while Azure was running");
        when(exerciseRepository.findByIdForUpdate(9L)).thenReturn(Optional.of(exercise));

        assertThatThrownBy(() -> store.attach(
                9L, "original transcript", "https://cdn/new.mp3", (short) 45))
                .isInstanceOfSatisfying(AppException.class,
                        exception -> assertThat(exception.getErrorCode())
                                .isEqualTo(ErrorCode.EXERCISE_EDIT_CONFLICT));

        verify(exerciseRepository, never()).saveAndFlush(any());
    }

    @Test
    void publishedExerciseCannotRegenerateAudio() {
        SkillExercise exercise = listeningDraft();
        exercise.setStatus(ExerciseStatus.PUBLISHED);
        when(exerciseRepository.findDetailedById(9L)).thenReturn(Optional.of(exercise));

        assertThatThrownBy(() -> store.loadSource(9L))
                .isInstanceOfSatisfying(AppException.class,
                        exception -> assertThat(exception.getErrorCode())
                                .isEqualTo(ErrorCode.EXERCISE_NOT_EDITABLE));
    }

    @Test
    void teacherCannotVoiceAnotherAuthorsDraft() {
        SkillExercise exercise = listeningDraft();
        when(exerciseRepository.findDetailedById(9L)).thenReturn(Optional.of(exercise));
        when(editorAccess.requireCanModify(exercise)).thenThrow(ErrorCode.ACCESS_DENIED.toException());

        assertThatThrownBy(() -> store.loadSource(9L))
                .isInstanceOfSatisfying(AppException.class,
                        exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));

        verify(itemRepository, never()).findAllByExerciseIdOrderByPositionAsc(any());
    }

    private SkillExercise listeningDraft() {
        return SkillExercise.builder()
                .id(9L)
                .skill(PracticeSkill.LISTENING)
                .cefrLevel(CefrLevel.A1)
                .title("At the station")
                .transcript("original transcript")
                .estimatedMinutes((short) 5)
                .status(ExerciseStatus.DRAFT)
                .build();
    }
}
