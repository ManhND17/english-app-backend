package com.example.english_app.service.vocabulary;

import com.example.english_app.dto.request.TopicRequest;
import com.example.english_app.entity.vocabulary.Topic;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.repository.vocabulary.StudentVocabularyProgressRepository;
import com.example.english_app.repository.vocabulary.TopicRepository;
import com.example.english_app.repository.vocabulary.VocabularyRepository;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import com.example.english_app.repository.classroom.AssignmentRepository;
import com.example.english_app.service.classroom.CourseContentAccess;
import org.mockito.Mockito;

class TopicServiceTest {

    private final TopicRepository topicRepository = mock(TopicRepository.class);
    private final TopicService service = new TopicService(topicRepository, mock(VocabularyRepository.class),
            mock(StudentVocabularyProgressRepository.class), mock(UserRepository.class), new CourseContentAccess(Mockito.mock(AssignmentRepository.class), Mockito.mock(UserRepository.class)));

    @Test
    void updateWithoutIsActiveKeepsADeactivatedTopicHidden() {
        Topic topic = topic(false);
        when(topicRepository.findById((short) 3)).thenReturn(Optional.of(topic));
        when(topicRepository.save(any(Topic.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.update((short) 3, new TopicRequest("Travel & Exploration", "Du lịch & Khám phá", null, null));

        assertFalse(topic.getIsActive());
        assertEquals("Du lịch & Khám phá", topic.getNameVi());
    }

    @Test
    void updateWithIsActiveStillTurnsTheTopicOn() {
        Topic topic = topic(false);
        when(topicRepository.findById((short) 3)).thenReturn(Optional.of(topic));
        when(topicRepository.save(any(Topic.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.update((short) 3, new TopicRequest("Travel", "Du lịch", null, true));

        assertTrue(topic.getIsActive());
    }

    @Test
    void deletingATopicStillInUseIsAConflictNotA500() {
        Topic topic = topic(true);
        when(topicRepository.findById((short) 3)).thenReturn(Optional.of(topic));
        doThrow(new DataIntegrityViolationException("fk_vocabulary_topic")).when(topicRepository).delete(topic);

        AppException error = assertThrows(AppException.class, () -> service.delete((short) 3));

        assertEquals(ErrorCode.TOPIC_IN_USE, error.getErrorCode());
    }

    private static Topic topic(boolean active) {
        return Topic.builder().id((short) 3).nameEn("Travel").nameVi("Du lịch").isActive(active).build();
    }
}
