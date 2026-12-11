package com.example.english_app.service.vocabulary;

import com.example.english_app.dto.request.VocabularyRequest;
import com.example.english_app.dto.response.VocabularyResponse;
import com.example.english_app.entity.enums.PartOfSpeech;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.enums.VocabularyStatus;
import com.example.english_app.entity.user.User;
import com.example.english_app.entity.vocabulary.Topic;
import com.example.english_app.entity.vocabulary.Vocabulary;
import com.example.english_app.entity.vocabulary.VocabularyImportBatch;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.repository.vocabulary.StudentVocabularyProgressRepository;
import com.example.english_app.repository.vocabulary.TopicRepository;
import com.example.english_app.repository.vocabulary.VocabularyRepository;
import com.example.english_app.service.gamification.MinigameQuestions;
import com.example.english_app.service.user.ContentAuthorAccess;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Optional;

import static com.example.english_app.constant.MinigameConstants.MISSING_AUDIO;
import static com.example.english_app.constant.MinigameConstants.MISSING_DEFINITION;
import static com.example.english_app.constant.MinigameConstants.MISSING_EXAMPLE_SENTENCE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import com.example.english_app.repository.course.AssignmentRepository;
import com.example.english_app.service.course.CourseContentAccess;
import org.mockito.Mockito;

/** The playable flag the admin sees for each word. */
class VocabularyServiceTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final VocabularyRepository vocabularyRepository = mock(VocabularyRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final ContentAuthorAccess authorAccess = mock(ContentAuthorAccess.class);
    private final TopicRepository topicRepository = mock(TopicRepository.class);
    private final VocabularyService service = new VocabularyService(vocabularyRepository, topicRepository,
            userRepository, mock(StudentVocabularyProgressRepository.class), objectMapper,
            new MinigameQuestions(vocabularyRepository, objectMapper), new CourseContentAccess(Mockito.mock(AssignmentRepository.class), Mockito.mock(UserRepository.class)),
            authorAccess);

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void adminSeesADraftWord() {
        signIn("ROLE_ADMIN");
        when(vocabularyRepository.findById(8L)).thenReturn(Optional.of(word().status(VocabularyStatus.DRAFT).build()));

        assertThat(service.getById(8L).getWord()).isEqualTo("luggage");
    }

    @Test
    void studentDoesNotSeeADraftWord() {
        signIn("ROLE_STUDENT");
        when(userRepository.findByEmail("someone@example.com"))
                .thenReturn(Optional.of(User.builder().id(7L).build()));
        when(vocabularyRepository.findById(8L)).thenReturn(Optional.of(word().status(VocabularyStatus.DRAFT).build()));

        AppException error = assertThrows(AppException.class, () -> service.getById(8L));
        assertThat(error.getErrorCode()).isEqualTo(ErrorCode.VOCABULARY_NOT_FOUND);
    }

    @Test
    void deletingAWordStudentsLearnedIsAConflictNotA500() {
        when(authorAccess.currentUser()).thenReturn(User.builder().id(1L).role(Role.ADMIN).build());
        Vocabulary vocabulary = word().build();
        when(vocabularyRepository.findById(8L)).thenReturn(Optional.of(vocabulary));
        doThrow(new DataIntegrityViolationException("fk_progress_vocabulary")).when(vocabularyRepository).delete(vocabulary);

        AppException error = assertThrows(AppException.class, () -> service.delete(8L));
        assertThat(error.getErrorCode()).isEqualTo(ErrorCode.VOCABULARY_IN_USE);
    }

    @Test
    void completeWordIsPlayable() {
        VocabularyResponse response = service.toResponse(word().build(), null);

        assertThat(response.isPlayable()).isTrue();
        assertThat(response.getMissingForGames()).isEmpty();
    }

    @Test
    void wordWithoutMeaningIsNotPlayable() {
        assertThat(missing(word().definitionVi("  "))).containsExactly(MISSING_DEFINITION);
    }

    @Test
    void wordWithoutAnyAudioIsNotPlayable() {
        assertThat(missing(word().audioUsUrl(null).audioUkUrl(null))).containsExactly(MISSING_AUDIO);
    }

    @Test
    void ukAudioAloneIsEnough() {
        assertThat(missing(word().audioUsUrl(null).audioUkUrl("https://cdn.test/luggage-uk.mp3"))).isEmpty();
    }

    @Test
    void wordWithoutExampleSentenceIsNotPlayable() {
        assertThat(missing(word().exampleSentencesJson(null))).containsExactly(MISSING_EXAMPLE_SENTENCE);
        assertThat(missing(word().exampleSentencesJson("[]"))).containsExactly(MISSING_EXAMPLE_SENTENCE);
    }

    @Test
    void exampleSentenceMustContainTheWord() {
        assertThat(missing(word().exampleSentencesJson(sentence("We packed our bags.")))).containsExactly(MISSING_EXAMPLE_SENTENCE);
    }

    @Test
    void everyMissingPieceIsListed() {
        assertThat(missing(word().definitionVi(null).audioUsUrl(null).exampleSentencesJson(null)))
                .containsExactly(MISSING_DEFINITION, MISSING_AUDIO, MISSING_EXAMPLE_SENTENCE);
    }

    @Test
    void editingNeverPublishesAWord() {
        AppException fromDraft = assertThrows(AppException.class,
                () -> VocabularyService.statusAfterEdit(VocabularyStatus.DRAFT, VocabularyStatus.PUBLISHED));
        AppException onCreate = assertThrows(AppException.class,
                () -> VocabularyService.statusAfterEdit(null, VocabularyStatus.PUBLISHED));

        assertThat(fromDraft.getErrorCode()).isEqualTo(ErrorCode.VOCABULARY_STATUS_TRANSITION_INVALID);
        assertThat(onCreate.getErrorCode()).isEqualTo(ErrorCode.VOCABULARY_STATUS_TRANSITION_INVALID);
    }

    @Test
    void editingCannotRejectAWord() {
        AppException error = assertThrows(AppException.class,
                () -> VocabularyService.statusAfterEdit(VocabularyStatus.PENDING_REVIEW, VocabularyStatus.REJECTED));

        assertThat(error.getErrorCode()).isEqualTo(ErrorCode.VOCABULARY_STATUS_TRANSITION_INVALID);
    }

    @Test
    void editStatusFollowsTheReviewWorkflow() {
        assertThat(VocabularyService.statusAfterEdit(null, null)).isEqualTo(VocabularyStatus.DRAFT);
        assertThat(VocabularyService.statusAfterEdit(VocabularyStatus.DRAFT, VocabularyStatus.PENDING_REVIEW))
                .isEqualTo(VocabularyStatus.PENDING_REVIEW);
        assertThat(VocabularyService.statusAfterEdit(VocabularyStatus.REJECTED, null)).isEqualTo(VocabularyStatus.DRAFT);
        assertThat(VocabularyService.statusAfterEdit(VocabularyStatus.REJECTED, VocabularyStatus.REJECTED))
                .isEqualTo(VocabularyStatus.DRAFT);
        assertThat(VocabularyService.statusAfterEdit(VocabularyStatus.REJECTED, VocabularyStatus.PENDING_REVIEW))
                .isEqualTo(VocabularyStatus.PENDING_REVIEW);
        assertThat(VocabularyService.statusAfterEdit(VocabularyStatus.PUBLISHED, VocabularyStatus.PUBLISHED))
                .isEqualTo(VocabularyStatus.PUBLISHED);
        assertThat(VocabularyService.statusAfterEdit(VocabularyStatus.PUBLISHED, VocabularyStatus.DRAFT))
                .isEqualTo(VocabularyStatus.DRAFT);
    }

    @Test
    void teacherMayEditAnImportedWordAwaitingReview() {
        User teacher = User.builder().id(3L).role(Role.TEACHER).build();
        when(authorAccess.currentUser()).thenReturn(teacher);
        Vocabulary imported = word().status(VocabularyStatus.PENDING_REVIEW)
                .createdBy(User.builder().id(1L).role(Role.ADMIN).build())
                .importBatch(VocabularyImportBatch.builder().id(5L).build())
                .build();
        when(vocabularyRepository.findById(8L)).thenReturn(Optional.of(imported));
        when(topicRepository.findById((short) 2)).thenReturn(Optional.of(Topic.builder().id((short) 2).build()));
        when(vocabularyRepository.save(imported)).thenReturn(imported);

        service.update(8L, request(VocabularyStatus.PENDING_REVIEW));

        assertThat(imported.getUpdatedBy()).isSameAs(teacher);
        assertThat(imported.getStatus()).isEqualTo(VocabularyStatus.PENDING_REVIEW);
    }

    @Test
    void teacherMayNotDeleteAnImportedWord() {
        when(authorAccess.currentUser()).thenReturn(User.builder().id(3L).role(Role.TEACHER).build());
        when(vocabularyRepository.findById(8L)).thenReturn(Optional.of(word().status(VocabularyStatus.PENDING_REVIEW)
                .importBatch(VocabularyImportBatch.builder().id(5L).build()).build()));

        AppException error = assertThrows(AppException.class, () -> service.delete(8L));

        assertThat(error.getErrorCode()).isEqualTo(ErrorCode.ACCESS_DENIED);
    }

    @Test
    void teacherMayNotEditAnotherTeachersOwnWord() {
        when(authorAccess.currentUser()).thenReturn(User.builder().id(3L).role(Role.TEACHER).build());
        doThrow(ErrorCode.ACCESS_DENIED.toException()).when(authorAccess)
                .requireAdminOrAuthor(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.eq(4L));
        when(vocabularyRepository.findById(8L)).thenReturn(Optional.of(word().status(VocabularyStatus.DRAFT)
                .createdBy(User.builder().id(4L).role(Role.TEACHER).build()).build()));

        AppException error = assertThrows(AppException.class,
                () -> service.update(8L, request(VocabularyStatus.DRAFT)));

        assertThat(error.getErrorCode()).isEqualTo(ErrorCode.ACCESS_DENIED);
    }

    @Test
    void editingSetsPartsOfSpeechInOrderAndClearsTheMissingFlag() {
        signIn("ROLE_ADMIN");
        when(authorAccess.currentUser()).thenReturn(User.builder().id(1L).role(Role.ADMIN).build());
        Vocabulary stored = word().status(VocabularyStatus.PENDING_REVIEW)
                .qualityFlags(java.util.EnumSet.of(com.example.english_app.entity.enums.VocabularyQualityFlag.POS_MISSING))
                .build();
        when(vocabularyRepository.findById(8L)).thenReturn(Optional.of(stored));
        when(topicRepository.findById((short) 2)).thenReturn(Optional.of(Topic.builder().id((short) 2).build()));
        when(vocabularyRepository.save(stored)).thenReturn(stored);
        VocabularyRequest request = request(VocabularyStatus.PENDING_REVIEW);
        request.setPartsOfSpeech(List.of(PartOfSpeech.VERB, PartOfSpeech.NOUN, PartOfSpeech.VERB));

        VocabularyResponse response = service.update(8L, request);

        assertThat(response.getPartsOfSpeech()).containsExactly("VERB", "NOUN");
        assertThat(stored.getQualityFlags()).doesNotContain(com.example.english_app.entity.enums.VocabularyQualityFlag.POS_MISSING);
    }

    private static VocabularyRequest request(VocabularyStatus status) {
        VocabularyRequest request = new VocabularyRequest();
        request.setTopicId((short) 2);
        request.setWord("luggage");
        request.setIpaTranscription("/ˈlʌɡɪdʒ/");
        request.setDefinitionVi("Hành lý");
        request.setAudioUsUrl("https://cdn.test/luggage-us.mp3");
        request.setStatus(status);
        return request;
    }

    private List<String> missing(Vocabulary.VocabularyBuilder word) {
        VocabularyResponse response = service.toResponse(word.build(), null);
        assertThat(response.isPlayable()).isEqualTo(response.getMissingForGames().isEmpty());
        return response.getMissingForGames();
    }

    private static Vocabulary.VocabularyBuilder word() {
        return Vocabulary.builder().id(8L).word("luggage").definitionVi("Hành lý").status(VocabularyStatus.PUBLISHED)
                .audioUsUrl("https://cdn.test/luggage-us.mp3")
                .exampleSentencesJson(sentence("Please put your luggage here."));
    }

    private static void signIn(String role) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                "someone@example.com", null, List.of(new SimpleGrantedAuthority(role))));
    }

    private static String sentence(String text) {
        return "[{\"sentence\": \"" + text + "\", \"translationVi\": \"x\"}]";
    }
}
