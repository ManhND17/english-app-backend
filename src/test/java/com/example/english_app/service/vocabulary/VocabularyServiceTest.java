package com.example.english_app.service.vocabulary;

import com.example.english_app.dto.response.VocabularyResponse;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.enums.VocabularyStatus;
import com.example.english_app.entity.user.User;
import com.example.english_app.entity.vocabulary.Vocabulary;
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
    private final VocabularyService service = new VocabularyService(vocabularyRepository, mock(TopicRepository.class),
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
