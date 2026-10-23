package com.example.english_app.service.practice;

import com.example.english_app.dto.request.practice.SkillExerciseItemRequest;
import com.example.english_app.dto.request.practice.SkillExerciseUpsertRequest;
import com.example.english_app.dto.response.practice.AdminSkillExerciseResponse;
import com.example.english_app.dto.response.practice.ExerciseContentIssueResponse;
import com.example.english_app.dto.response.practice.ExerciseContentValidationResponse;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.ExerciseItemType;
import com.example.english_app.entity.enums.ExerciseOrigin;
import com.example.english_app.entity.enums.ExerciseStatus;
import com.example.english_app.entity.enums.PracticeSkill;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.practice.SkillExercise;
import com.example.english_app.entity.practice.SkillExerciseItem;
import com.example.english_app.entity.user.User;
import com.example.english_app.entity.vocabulary.Topic;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.practice.GrammarPointRepository;
import com.example.english_app.repository.practice.SkillExerciseItemRepository;
import com.example.english_app.repository.practice.SkillExerciseRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.repository.vocabulary.TopicRepository;
import com.example.english_app.service.storage.StoredFileStore;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SkillExerciseAdminServiceTest {

    @Mock
    private SkillExerciseRepository exerciseRepository;
    @Mock
    private SkillExerciseItemRepository itemRepository;
    @Mock
    private GrammarPointRepository grammarPointRepository;
    @Mock
    private TopicRepository topicRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private ExerciseContentValidator contentValidator;
    @Mock
    private StoredFileStore storedFileStore;
    @Mock
    private com.example.english_app.service.notification.NotificationOutboxService notificationOutboxService;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private SkillExerciseAdminService service;
    private User admin;
    private Topic topic;

    @BeforeEach
    void setUp() {
        service = new SkillExerciseAdminService(
                exerciseRepository,
                itemRepository,
                grammarPointRepository,
                topicRepository,
                new SkillExerciseEditorAccess(userRepository),
                contentValidator,
                storedFileStore,
                notificationOutboxService);
        admin = User.builder()
                .id(7L)
                .email("admin@example.com")
                .fullName("Admin")
                .role(Role.ADMIN)
                .build();
        topic = Topic.builder().id((short) 2).nameVi("Đời sống").isActive(true).build();
        loginAs(admin);
        lenient().when(userRepository.findByEmail(admin.getEmail())).thenReturn(Optional.of(admin));
        lenient().when(contentValidator.validate(any(), anyList(), any()))
                .thenReturn(new ExerciseContentValidationResponse(true, List.of(), List.of()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void createsManualDraftWithAuditOwnerAndItems() {
        when(userRepository.findByEmail(admin.getEmail())).thenReturn(Optional.of(admin));
        when(topicRepository.findByIdAndIsActiveTrue((short) 2)).thenReturn(Optional.of(topic));
        when(exerciseRepository.saveAndFlush(any())).thenAnswer(invocation -> {
            SkillExercise saved = invocation.getArgument(0);
            saved.setId(10L);
            return saved;
        });
        when(itemRepository.saveAllAndFlush(anyList())).thenAnswer(invocation -> invocation.getArgument(0));

        AdminSkillExerciseResponse response = service.create(request(null));

        assertThat(response.id()).isEqualTo(10L);
        assertThat(response.status()).isEqualTo(ExerciseStatus.DRAFT);
        assertThat(response.origin()).isEqualTo(ExerciseOrigin.MANUAL);
        assertThat(response.createdBy().id()).isEqualTo(7L);
        ArgumentCaptor<List<SkillExerciseItem>> itemCaptor = ArgumentCaptor.forClass(List.class);
        verify(itemRepository).saveAllAndFlush(itemCaptor.capture());
        assertThat(itemCaptor.getValue()).hasSize(5).allMatch(item -> item.getExercise().getId().equals(10L));
    }

    @Test
    void createsGeneratedDraftWithAiOriginAndAuthenticatedAdmin() {
        when(userRepository.findByEmail(admin.getEmail())).thenReturn(Optional.of(admin));
        when(topicRepository.findByIdAndIsActiveTrue((short) 2)).thenReturn(Optional.of(topic));
        when(exerciseRepository.saveAndFlush(any())).thenAnswer(invocation -> {
            SkillExercise incoming = invocation.getArgument(0);
            assertThat(incoming.getLockVersion()).isNull();
            return SkillExercise.builder()
                    .id(11L)
                    .skill(incoming.getSkill())
                    .cefrLevel(incoming.getCefrLevel())
                    .topic(incoming.getTopic())
                    .grammarPoint(incoming.getGrammarPoint())
                    .title(incoming.getTitle())
                    .passage(incoming.getPassage())
                    .transcript(incoming.getTranscript())
                    .estimatedMinutes(incoming.getEstimatedMinutes())
                    .status(incoming.getStatus())
                    .version(incoming.getVersion())
                    .origin(incoming.getOrigin())
                    .createdBy(incoming.getCreatedBy())
                    .lockVersion(0L)
                    .build();
        });
        when(itemRepository.saveAllAndFlush(anyList())).thenAnswer(invocation -> invocation.getArgument(0));

        AdminSkillExerciseResponse response = service.createGeneratedDraft(request(null));

        assertThat(response.id()).isEqualTo(11L);
        assertThat(response.origin()).isEqualTo(ExerciseOrigin.AI);
        assertThat(response.createdBy().id()).isEqualTo(7L);
        ArgumentCaptor<List<SkillExerciseItem>> itemCaptor = ArgumentCaptor.forClass(List.class);
        verify(itemRepository).saveAllAndFlush(itemCaptor.capture());
        assertThat(itemCaptor.getValue()).hasSize(5).allMatch(item -> Long.valueOf(11L).equals(item.getExercise().getId()));
    }

    @Test
    void changingListeningTranscriptClearsAndQueuesOldServerAudio() {
        SkillExercise draft = publishedExercise();
        draft.setSkill(PracticeSkill.LISTENING);
        draft.setStatus(ExerciseStatus.DRAFT);
        draft.setPassage(null);
        draft.setTranscript("old transcript");
        draft.setAudioUrl("https://cdn/old.mp3");
        draft.setAudioDurationSeconds((short) 45);
        when(exerciseRepository.findByIdForUpdate(20L)).thenReturn(Optional.of(draft));
        when(topicRepository.findByIdAndIsActiveTrue((short) 2)).thenReturn(Optional.of(topic));
        when(exerciseRepository.saveAndFlush(draft)).thenReturn(draft);
        when(itemRepository.saveAllAndFlush(anyList())).thenAnswer(invocation -> invocation.getArgument(0));

        AdminSkillExerciseResponse response = service.update(20L, listeningRequest("new transcript", 0L));

        assertThat(response.audioUrl()).isNull();
        assertThat(response.audioDurationSeconds()).isNull();
        verify(storedFileStore).queueDeletionByUrl("https://cdn/old.mp3");
    }

    @Test
    void rejectsClientManagedListeningAudio() {
        SkillExercise draft = publishedExercise();
        draft.setSkill(PracticeSkill.LISTENING);
        draft.setStatus(ExerciseStatus.DRAFT);
        when(exerciseRepository.findByIdForUpdate(20L)).thenReturn(Optional.of(draft));
        SkillExerciseUpsertRequest request = new SkillExerciseUpsertRequest(
                PracticeSkill.LISTENING,
                CefrLevel.A1,
                (short) 2,
                null,
                "Listening exercise",
                null,
                "word ".repeat(80),
                "https://untrusted.example/audio.mp3",
                (short) 45,
                (short) 5,
                0L,
                request(null).items());

        assertThatThrownBy(() -> service.update(20L, request))
                .isInstanceOfSatisfying(AppException.class,
                        exception -> assertThat(exception.getErrorCode())
                                .isEqualTo(ErrorCode.EXERCISE_INVALID_CONTENT));

        verify(exerciseRepository, never()).saveAndFlush(any());
    }

    @Test
    void updatingPublishedExerciseCreatesSuccessorDraftWithoutMutatingPublishedRow() {
        SkillExercise published = publishedExercise();
        when(exerciseRepository.findByIdForUpdate(20L)).thenReturn(Optional.of(published));
        when(exerciseRepository.existsByPreviousVersionId(20L)).thenReturn(false);
        when(userRepository.findByEmail(admin.getEmail())).thenReturn(Optional.of(admin));
        when(topicRepository.findByIdAndIsActiveTrue((short) 2)).thenReturn(Optional.of(topic));
        when(exerciseRepository.saveAndFlush(any())).thenAnswer(invocation -> {
            SkillExercise saved = invocation.getArgument(0);
            saved.setId(21L);
            return saved;
        });
        when(itemRepository.saveAllAndFlush(anyList())).thenAnswer(invocation -> invocation.getArgument(0));

        AdminSkillExerciseResponse response = service.update(20L, request(0L));

        assertThat(response.id()).isEqualTo(21L);
        assertThat(response.version()).isEqualTo((short) 2);
        assertThat(response.previousVersionId()).isEqualTo(20L);
        assertThat(response.status()).isEqualTo(ExerciseStatus.DRAFT);
        assertThat(published.getStatus()).isEqualTo(ExerciseStatus.PUBLISHED);
    }

    @Test
    void updatesDraftInPlaceAndReplacesItsItemAggregate() {
        SkillExercise draft = publishedExercise();
        draft.setStatus(ExerciseStatus.DRAFT);
        draft.setLockVersion(2L);
        when(exerciseRepository.findByIdForUpdate(20L)).thenReturn(Optional.of(draft));
        when(topicRepository.findByIdAndIsActiveTrue((short) 2)).thenReturn(Optional.of(topic));
        when(exerciseRepository.saveAndFlush(draft)).thenReturn(draft);
        when(itemRepository.saveAllAndFlush(anyList())).thenAnswer(invocation -> invocation.getArgument(0));

        AdminSkillExerciseResponse response = service.update(20L, request(2L));

        assertThat(response.id()).isEqualTo(20L);
        assertThat(response.title()).isEqualTo("Reading exercise");
        verify(itemRepository).deleteAllByExerciseId(20L);
        verify(itemRepository).saveAllAndFlush(anyList());
    }

    @Test
    void publishingSuccessorArchivesPreviousVersionInTheSameServiceCall() {
        SkillExercise previous = publishedExercise();
        SkillExercise draft = SkillExercise.builder()
                .id(21L)
                .skill(PracticeSkill.READING)
                .cefrLevel(CefrLevel.A1)
                .topic(topic)
                .title("Version 2")
                .passage("text")
                .estimatedMinutes((short) 5)
                .status(ExerciseStatus.DRAFT)
                .version((short) 2)
                .previousVersion(previous)
                .origin(ExerciseOrigin.MANUAL)
                .lockVersion(0L)
                .build();
        List<SkillExerciseItem> items = List.of();
        when(exerciseRepository.findByIdForUpdate(21L)).thenReturn(Optional.of(draft));
        when(exerciseRepository.findByIdForUpdate(20L)).thenReturn(Optional.of(previous));
        when(itemRepository.findAllByExerciseIdOrderByPositionAsc(21L)).thenReturn(items);
        when(userRepository.findByEmail(admin.getEmail())).thenReturn(Optional.of(admin));
        when(exerciseRepository.saveAndFlush(draft)).thenReturn(draft);

        AdminSkillExerciseResponse response = service.publish(21L);

        assertThat(previous.getStatus()).isEqualTo(ExerciseStatus.ARCHIVED);
        assertThat(draft.getStatus()).isEqualTo(ExerciseStatus.PUBLISHED);
        assertThat(draft.getPublishedBy()).isEqualTo(admin);
        assertThat(draft.getPublishedAt()).isNotNull();
        assertThat(response.status()).isEqualTo(ExerciseStatus.PUBLISHED);
        verify(exerciseRepository).save(previous);
    }

    @Test
    void publishingATeachersDraftTellsTheTeacher() {
        User teacher = User.builder().id(8L).email("t@example.com").fullName("Teacher").role(Role.TEACHER).build();
        SkillExercise draft = publishedExercise();
        draft.setStatus(ExerciseStatus.DRAFT);
        draft.setCreatedBy(teacher);
        when(exerciseRepository.findByIdForUpdate(20L)).thenReturn(Optional.of(draft));
        when(itemRepository.findAllByExerciseIdOrderByPositionAsc(20L)).thenReturn(List.of());
        when(exerciseRepository.saveAndFlush(draft)).thenReturn(draft);

        service.publish(20L);

        verify(notificationOutboxService).enqueue(org.mockito.ArgumentMatchers.eq(8L), any(),
                org.mockito.ArgumentMatchers.eq("Bài luyện đã được duyệt"), any(),
                org.mockito.ArgumentMatchers.eq("exercise-published:20"), any());
    }

    @Test
    void invalidDraftCannotArchiveItsPublishedPredecessor() {
        SkillExercise previous = publishedExercise();
        SkillExercise draft = SkillExercise.builder()
                .id(21L)
                .status(ExerciseStatus.DRAFT)
                .previousVersion(previous)
                .build();
        when(exerciseRepository.findByIdForUpdate(21L)).thenReturn(Optional.of(draft));
        when(itemRepository.findAllByExerciseIdOrderByPositionAsc(21L)).thenReturn(List.of());
        ExerciseContentValidationResponse invalid = new ExerciseContentValidationResponse(
                false,
                List.of(new ExerciseContentIssueResponse(
                        "ITEM_COUNT", "items", null, "Bài luyện phải có từ 5 đến 8 câu hỏi")),
                List.of());
        when(contentValidator.validate(draft, List.of(), ExerciseContentValidator.Phase.PUBLISH))
                .thenReturn(invalid);

        assertThatThrownBy(() -> service.publish(21L))
                .isInstanceOfSatisfying(AppException.class,
                        exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.EXERCISE_INVALID_CONTENT));

        assertThat(previous.getStatus()).isEqualTo(ExerciseStatus.PUBLISHED);
        verify(exerciseRepository, never()).save(previous);
        verify(exerciseRepository, never()).saveAndFlush(draft);
    }

    @Test
    void rejectsStaleDraftUpdateBeforeWritingAnything() {
        SkillExercise draft = publishedExercise();
        draft.setStatus(ExerciseStatus.DRAFT);
        draft.setLockVersion(3L);
        when(exerciseRepository.findByIdForUpdate(20L)).thenReturn(Optional.of(draft));

        assertThatThrownBy(() -> service.update(20L, request(2L)))
                .isInstanceOfSatisfying(AppException.class,
                        exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.EXERCISE_EDIT_CONFLICT));

        verify(exerciseRepository, never()).saveAndFlush(any());
    }

    @Test
    void onlyDraftCanBeDeleted() {
        when(exerciseRepository.findByIdForUpdate(20L)).thenReturn(Optional.of(publishedExercise()));

        assertThatThrownBy(() -> service.delete(20L))
                .isInstanceOfSatisfying(AppException.class,
                        exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.EXERCISE_NOT_EDITABLE));

        verify(exerciseRepository, never()).delete(any());
    }

    @Test
    void teacherEditsOwnDraftInPlace() {
        User teacher = teacher(8L, "teacher@example.com");
        SkillExercise draft = publishedExercise();
        draft.setStatus(ExerciseStatus.DRAFT);
        draft.setCreatedBy(teacher);
        when(exerciseRepository.findByIdForUpdate(20L)).thenReturn(Optional.of(draft));
        when(topicRepository.findByIdAndIsActiveTrue((short) 2)).thenReturn(Optional.of(topic));
        when(exerciseRepository.saveAndFlush(draft)).thenReturn(draft);
        when(itemRepository.saveAllAndFlush(anyList())).thenAnswer(invocation -> invocation.getArgument(0));

        AdminSkillExerciseResponse response = service.update(20L, request(0L));

        assertThat(response.id()).isEqualTo(20L);
        assertThat(response.createdBy().id()).isEqualTo(8L);
    }

    @Test
    void teacherCannotEditAnotherAuthorsDraft() {
        teacher(8L, "teacher@example.com");
        SkillExercise draft = publishedExercise();
        draft.setStatus(ExerciseStatus.DRAFT);
        when(exerciseRepository.findByIdForUpdate(20L)).thenReturn(Optional.of(draft));

        assertThatThrownBy(() -> service.update(20L, request(0L)))
                .isInstanceOfSatisfying(AppException.class,
                        exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));

        verify(exerciseRepository, never()).saveAndFlush(any());
    }

    @Test
    void teacherCannotCreateSuccessorOfPublishedExercise() {
        User teacher = teacher(8L, "teacher@example.com");
        SkillExercise published = publishedExercise();
        published.setCreatedBy(teacher);
        when(exerciseRepository.findByIdForUpdate(20L)).thenReturn(Optional.of(published));

        assertThatThrownBy(() -> service.update(20L, request(0L)))
                .isInstanceOfSatisfying(AppException.class,
                        exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));

        verify(exerciseRepository, never()).saveAndFlush(any());
    }

    @Test
    void teacherDeletesOnlyOwnDraft() {
        User teacher = teacher(8L, "teacher@example.com");
        SkillExercise own = publishedExercise();
        own.setStatus(ExerciseStatus.DRAFT);
        own.setCreatedBy(teacher);
        SkillExercise foreign = publishedExercise();
        foreign.setId(30L);
        foreign.setStatus(ExerciseStatus.DRAFT);
        when(exerciseRepository.findByIdForUpdate(20L)).thenReturn(Optional.of(own));
        when(exerciseRepository.findByIdForUpdate(30L)).thenReturn(Optional.of(foreign));

        service.delete(20L);
        assertThatThrownBy(() -> service.delete(30L))
                .isInstanceOfSatisfying(AppException.class,
                        exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));

        verify(exerciseRepository).delete(own);
        verify(exerciseRepository, never()).delete(foreign);
    }

    @Test
    void teacherDraftIsAuthoredByTheTeacher() {
        User teacher = teacher(8L, "teacher@example.com");
        when(topicRepository.findByIdAndIsActiveTrue((short) 2)).thenReturn(Optional.of(topic));
        when(exerciseRepository.saveAndFlush(any())).thenAnswer(invocation -> {
            SkillExercise saved = invocation.getArgument(0);
            saved.setId(12L);
            return saved;
        });
        when(itemRepository.saveAllAndFlush(anyList())).thenAnswer(invocation -> invocation.getArgument(0));

        AdminSkillExerciseResponse response = service.createGeneratedDraft(request(null));

        assertThat(response.status()).isEqualTo(ExerciseStatus.DRAFT);
        assertThat(response.createdBy().id()).isEqualTo(teacher.getId());
    }

    /** Signs in as a teacher for the rest of the test. */
    private User teacher(Long id, String email) {
        User teacher = User.builder().id(id).email(email).fullName("Teacher").role(Role.TEACHER).build();
        loginAs(teacher);
        when(userRepository.findByEmail(email)).thenReturn(Optional.of(teacher));
        return teacher;
    }

    private void loginAs(User user) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                user.getEmail(), "n/a", List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name()))));
    }

    private SkillExercise publishedExercise() {
        return SkillExercise.builder()
                .id(20L)
                .skill(PracticeSkill.READING)
                .cefrLevel(CefrLevel.A1)
                .topic(topic)
                .title("Version 1")
                .passage("text")
                .estimatedMinutes((short) 5)
                .status(ExerciseStatus.PUBLISHED)
                .version((short) 1)
                .origin(ExerciseOrigin.MANUAL)
                .createdBy(admin)
                .lockVersion(0L)
                .build();
    }

    private SkillExerciseUpsertRequest request(Long lockVersion) {
        List<SkillExerciseItemRequest> items = java.util.stream.IntStream.rangeClosed(1, 5)
                .mapToObj(index -> new SkillExerciseItemRequest(
                        (short) index,
                        ExerciseItemType.MULTIPLE_CHOICE,
                        json("{\"question\":\"Question?\"}"),
                        json("""
                                [{"key":"A","text":"one"},{"key":"B","text":"two"},
                                 {"key":"C","text":"three"},{"key":"D","text":"four"}]
                                """),
                        "A",
                        null,
                        "Giải thích"))
                .toList();
        return new SkillExerciseUpsertRequest(
                PracticeSkill.READING,
                CefrLevel.A1,
                (short) 2,
                null,
                "Reading exercise",
                "word ".repeat(80),
                null,
                null,
                null,
                (short) 5,
                lockVersion,
                items);
    }

    private SkillExerciseUpsertRequest listeningRequest(String transcript, Long lockVersion) {
        return new SkillExerciseUpsertRequest(
                PracticeSkill.LISTENING,
                CefrLevel.A1,
                (short) 2,
                null,
                "Listening exercise",
                null,
                transcript,
                null,
                null,
                (short) 5,
                lockVersion,
                request(null).items());
    }

    private JsonNode json(String value) {
        try {
            return objectMapper.readTree(value);
        } catch (Exception exception) {
            throw new AssertionError(exception);
        }
    }
}
