package com.example.english_app.service.user;

import com.example.english_app.entity.enums.AuthProvider;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.subscription.PaymentTransactionRepository;
import com.example.english_app.repository.subscription.StoreSubscriptionRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.repository.vocabulary.VocabularyRepository;
import com.example.english_app.service.storage.StoredFileStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AccountDataPurgeServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private JdbcTemplate jdbcTemplate;
    @Mock
    private StoredFileStore storedFileStore;
    @Mock
    private AccountIdentityAnonymizer identityAnonymizer;
    @Mock
    private VocabularyRepository vocabularyRepository;
    @Mock
    private PaymentTransactionRepository paymentTransactionRepository;
    @Mock
    private StoreSubscriptionRepository storeSubscriptionRepository;

    @InjectMocks
    private AccountDataPurgeService service;

    @Test
    void purge_anonymizesStudentAndDeletesCourseAssessmentsBeforePlacementSessions() {
        User user = User.builder()
                .id(42L)
                .email("student@example.com")
                .password("old-hash")
                .phone("0900000000")
                .fullName("Student Name")
                .avatarUrl("https://example.com/avatar.png")
                .provider(AuthProvider.GOOGLE)
                .providerId("google-id")
                .role(Role.STUDENT)
                .isActive(false)
                .onboardingCompleted(true)
                .build();
        when(userRepository.findByIdForUpdate(42L)).thenReturn(Optional.of(user));
        when(jdbcTemplate.queryForList(anyString(), eq(String.class), eq(42L), eq(42L), eq(42L), eq(42L)))
                .thenReturn(new ArrayList<>());

        service.purge(42L);

        verify(identityAnonymizer).anonymize(user);
        assertThat(user.getDeletedAt()).isNotNull();

        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate, atLeastOnce()).update(sqlCaptor.capture(), eq(42L));
        List<String> statements = sqlCaptor.getAllValues();
        assertThat(statements).anySatisfy(sql -> assertThat(sql).contains("course_assessments"));
        assertThat(statements).anySatisfy(sql -> assertThat(sql).contains("learning_events"));
        assertThat(statements).anySatisfy(sql -> assertThat(sql).contains("learner_profiles"));
        assertThat(statements).anySatisfy(sql -> assertThat(sql).contains("learner_milestones"));
        assertThat(statements).anySatisfy(sql -> assertThat(sql).contains("learner_progress_snapshots"));
        assertThat(statements).anySatisfy(sql -> assertThat(sql).contains("student_daily_activity"));
        assertThat(statements).anySatisfy(sql -> assertThat(sql).contains("today_plans"));

        int assessmentsIndex = statements.indexOf("DELETE FROM course_assessments WHERE student_id = ?");
        int sessionsIndex = statements.indexOf("DELETE FROM placement_test_sessions WHERE student_id = ?");
        assertThat(assessmentsIndex).isGreaterThanOrEqualTo(0);
        assertThat(assessmentsIndex).isLessThan(sessionsIndex);
    }

    @Test
    void purge_isIdempotentForCompletedTombstone() {
        User user = User.builder()
                .id(42L)
                .email("deleted@example.invalid")
                .fullName("Deleted User")
                .role(Role.STUDENT)
                .isActive(false)
                .deletedAt(LocalDateTime.now())
                .build();
        when(userRepository.findByIdForUpdate(42L)).thenReturn(Optional.of(user));

        service.purge(42L);

        verify(identityAnonymizer, never()).anonymize(user);
    }

    @Test
    void hardDelete_keepsAnAnonymousRowWhenTheAccountHasPaid() {
        User user = User.builder().id(42L).email("student@example.com").role(Role.STUDENT).build();
        when(userRepository.findByIdForUpdate(42L)).thenReturn(Optional.of(user));
        when(jdbcTemplate.queryForList(anyString(), eq(String.class), eq(42L), eq(42L), eq(42L), eq(42L)))
                .thenReturn(new ArrayList<>());
        when(paymentTransactionRepository.existsByUserId(42L)).thenReturn(false);
        when(storeSubscriptionRepository.existsByUserId(42L)).thenReturn(true);

        service.hardDelete(42L);

        verify(identityAnonymizer).anonymize(user);
        assertThat(user.getDeletedAt()).isNotNull();
        verify(userRepository, never()).delete(user);
        verify(jdbcTemplate, never()).update(eq("DELETE FROM payment_transactions WHERE user_id = ?"), eq(42L));
        verify(jdbcTemplate, never()).update(eq("DELETE FROM store_subscriptions WHERE user_id = ?"), eq(42L));
    }

    @Test
    void hardDelete_removesTheRowWhenThereIsNoBillingHistory() {
        User user = User.builder().id(42L).email("student@example.com").role(Role.STUDENT).build();
        when(userRepository.findByIdForUpdate(42L)).thenReturn(Optional.of(user));
        when(jdbcTemplate.queryForList(anyString(), eq(String.class), eq(42L), eq(42L), eq(42L), eq(42L)))
                .thenReturn(new ArrayList<>());

        service.hardDelete(42L);

        verify(userRepository).delete(user);
        verify(identityAnonymizer, never()).anonymize(user);
    }

    @Test
    void hardDelete_refusesToDeleteLastActiveAdmin() {
        User admin = User.builder()
                .id(1L)
                .email("admin@example.com")
                .role(Role.ADMIN)
                .isActive(true)
                .build();
        when(userRepository.lockActiveIdsByRole(Role.ADMIN)).thenReturn(List.of(1L));
        when(userRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(admin));

        assertThatThrownBy(() -> service.hardDelete(1L))
                .isInstanceOf(AppException.class)
                .extracting(error -> ((AppException) error).getErrorCode())
                .isEqualTo(ErrorCode.CANNOT_DEACTIVATE_LAST_ADMIN);

        verify(userRepository, never()).delete(any());
    }

    @Test
    void purge_doesNotQueueAvatarForDeletionWhenNotOwnedByUser() {
        User user = User.builder()
                .id(1L)
                .email("user_a@example.com")
                .role(Role.STUDENT)
                .avatarUrl("https://example.com/user_b_avatar.png")
                .build();
        when(userRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(user));
        when(jdbcTemplate.queryForList(anyString(), eq(String.class), eq(1L), eq(1L), eq(1L), eq(1L)))
                .thenReturn(new ArrayList<>());
        when(storedFileStore.isOwnedBy("https://example.com/user_b_avatar.png", 1L)).thenReturn(false);

        service.purge(1L);

        verify(storedFileStore, never()).queueDeletionByUrl("https://example.com/user_b_avatar.png");
    }

    @Test
    void purge_queuesAvatarForDeletionWhenOwnedByUser() {
        User user = User.builder()
                .id(1L)
                .email("user_a@example.com")
                .role(Role.STUDENT)
                .avatarUrl("https://example.com/my_avatar.png")
                .build();
        when(userRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(user));
        when(jdbcTemplate.queryForList(anyString(), eq(String.class), eq(1L), eq(1L), eq(1L), eq(1L)))
                .thenReturn(new ArrayList<>());
        when(storedFileStore.isOwnedBy("https://example.com/my_avatar.png", 1L)).thenReturn(true);

        service.purge(1L);

        verify(storedFileStore).queueDeletionByUrl("https://example.com/my_avatar.png");
    }
}
