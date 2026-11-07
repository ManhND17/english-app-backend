package com.example.english_app.service.classroom;

import com.example.english_app.entity.classroom.Assignment;
import com.example.english_app.entity.enums.ContentScope;
import com.example.english_app.entity.enums.ModuleType;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.classroom.AssignmentRepository;
import com.example.english_app.repository.user.UserRepository;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** The shared library is open to every learner; the course library only through an open assignment. */
class CourseContentAccessTest {

    private final AssignmentRepository assignments = mock(AssignmentRepository.class);
    private final CourseContentAccess access = new CourseContentAccess(assignments, mock(UserRepository.class));

    @Test
    void sharedLibraryIsOpenToEveryLearner() {
        assertTrue(access.usable(7L, ContentScope.SYSTEM, ModuleType.SPEAKING, 3L));
        assertTrue(access.usable(null, ContentScope.SYSTEM, ModuleType.SPEAKING, 3L));
        verifyNoInteractions(assignments);
    }

    @Test
    void courseLibraryNeedsAnOpenAssignment() {
        when(assignments.existsByStudentIdAndModuleTypeAndRefId(7L, ModuleType.SPEAKING, 3L)).thenReturn(false);
        assertFalse(access.usable(7L, ContentScope.COURSE, ModuleType.SPEAKING, 3L));
        AppException error = assertThrows(AppException.class,
                () -> access.requireAssigned(7L, ContentScope.COURSE, ModuleType.SPEAKING, 3L));
        assertEquals(ErrorCode.ASSIGNMENT_CONTENT_UNAVAILABLE, error.getErrorCode());

        when(assignments.existsByStudentIdAndModuleTypeAndRefId(7L, ModuleType.SPEAKING, 3L)).thenReturn(true);
        assertTrue(access.usable(7L, ContentScope.COURSE, ModuleType.SPEAKING, 3L));
    }

    @Test
    void courseLibraryIsClosedToGuests() {
        assertFalse(access.usable(null, ContentScope.COURSE, ModuleType.PRONUNCIATION, 5L));
    }

    @Test
    void anAssignmentOpensOnItsDay() {
        LocalDateTime monday = LocalDateTime.of(2026, 11, 9, 0, 0);
        Assignment wednesday = Assignment.builder().availableFrom(monday.plusDays(2)).build();
        assertFalse(wednesday.isOpenAt(monday.plusDays(1)));
        assertTrue(wednesday.isOpenAt(monday.plusDays(2)));
        assertTrue(Assignment.builder().build().isOpenAt(monday), "Handed-out assignments open at once");
    }
}
