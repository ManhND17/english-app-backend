package com.example.english_app.service.user;

import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.subscription.PaymentTransactionRepository;
import com.example.english_app.repository.subscription.StoreSubscriptionRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.repository.vocabulary.VocabularyRepository;
import com.example.english_app.service.storage.StoredFileStore;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class AccountDataPurgeService {

    private static final List<String> DELETE_PERSONAL_DATA_SQL = List.of(
            "DELETE FROM notification_push_deliveries WHERE outbox_event_id IN "
                    + "(SELECT id FROM notification_outbox WHERE recipient_id = ?)",
            "DELETE FROM notifications WHERE user_id = ?",
            "DELETE FROM notification_outbox WHERE recipient_id = ?",
            "DELETE FROM user_device_tokens WHERE user_id = ?",
            "DELETE FROM announcements WHERE sender_id = ?",

            "DELETE FROM assignment_submissions WHERE student_id = ?",
            "DELETE FROM class_students WHERE student_id = ?",

            "DELETE FROM speaking_job_attempts WHERE job_id IN "
                    + "(SELECT id FROM speaking_jobs WHERE session_id IN "
                    + "(SELECT id FROM speaking_sessions WHERE student_id = ?))",
            "DELETE FROM speaking_jobs WHERE session_id IN "
                    + "(SELECT id FROM speaking_sessions WHERE student_id = ?)",
            "DELETE FROM speaking_reward_ledger WHERE student_id = ?",
            "DELETE FROM speaking_start_requests WHERE student_id = ?",
            "DELETE FROM speaking_turns WHERE session_id IN "
                    + "(SELECT id FROM speaking_sessions WHERE student_id = ?)",
            "DELETE FROM speaking_sessions WHERE student_id = ?",
            "DELETE FROM speaking_scenarios WHERE owner_id = ?",

            "DELETE FROM placement_pronunciation_submissions WHERE session_id IN "
                    + "(SELECT id FROM placement_test_sessions WHERE student_id = ?)",
            "DELETE FROM placement_test_answers WHERE session_id IN "
                    + "(SELECT id FROM placement_test_sessions WHERE student_id = ?)",
            "DELETE FROM placement_test_sessions WHERE student_id = ?",
            "DELETE FROM roadmap_generation_jobs WHERE student_id = ?",
            "DELETE FROM roadmap_module_progress WHERE student_id = ?",
            "DELETE FROM roadmap_versions WHERE student_id = ?",
            "DELETE FROM student_onboarding WHERE student_id = ?",

            "DELETE FROM today_plans WHERE student_id = ?",
            "DELETE FROM student_daily_activity WHERE student_id = ?",
            "DELETE FROM learner_milestones WHERE student_id = ?",
            "DELETE FROM learner_progress_snapshots WHERE student_id = ?",
            "DELETE FROM learner_skill_states WHERE student_id = ?",
            "DELETE FROM learner_profiles WHERE student_id = ?",
            "DELETE FROM learning_events WHERE student_id = ?",

            "DELETE FROM minigame_results WHERE student_id = ?",
            "DELETE FROM minigame_rounds WHERE student_id = ?",
            "DELETE FROM student_vocabulary_progress WHERE student_id = ?",
            "DELETE FROM pronunciation_practice_logs WHERE student_id = ?",
            // Answers go with their attempt (ON DELETE CASCADE).
            "DELETE FROM skill_exercise_attempts WHERE student_id = ?",
            "DELETE FROM student_phoneme_bookmarks WHERE student_id = ?",
            "DELETE FROM daily_goals WHERE student_id = ?",
            "DELETE FROM xp_transactions WHERE student_id = ?",
            "DELETE FROM student_stats WHERE student_id = ?",
            "DELETE FROM failed_jobs WHERE student_id = ?",
            "DELETE FROM idempotency_keys WHERE user_id = ?"
    );

    /**
     * Records kept by the self-service purge (billing, the request itself) that a hard delete removes too, unless the
     * account has billing history (see {@link #hardDelete}).
     */
    private static final List<String> DELETE_ACCOUNT_RECORDS_SQL = List.of(
            "DELETE FROM payment_transactions WHERE user_id = ?",
            "DELETE FROM store_subscriptions WHERE user_id = ?",
            "DELETE FROM user_subscriptions WHERE user_id = ?",
            "DELETE FROM account_deletion_requests WHERE user_id = ?"
    );

    private final UserRepository userRepository;
    private final VocabularyRepository vocabularyRepository;

    /** Every DELETE a hard delete runs, in order; exposed so a schema test can check no user table is missed. */
    public static List<String> hardDeleteStatements() {
        return java.util.stream.Stream.concat(DELETE_PERSONAL_DATA_SQL.stream(), DELETE_ACCOUNT_RECORDS_SQL.stream())
                .toList();
    }
    private final JdbcTemplate jdbcTemplate;
    private final StoredFileStore storedFileStore;
    private final AccountIdentityAnonymizer identityAnonymizer;
    private final PaymentTransactionRepository paymentTransactionRepository;
    private final StoreSubscriptionRepository storeSubscriptionRepository;

    @Transactional
    public void purge(Long userId) {
        User user = userRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> ErrorCode.USER_NOT_FOUND.toException());
        if (user.getDeletedAt() != null) {
            return;
        }
        if (!Role.STUDENT.equals(user.getRole())) {
            throw ErrorCode.ACCESS_DENIED.toException();
        }

        int deletedRows = deletePersonalData(user);
        // Supports legacy requests created before identity release moved to request time.
        keepAnonymizedForBilling(user);

        log.info("Account data purge completed: userId={}, deletedRows={}", userId, deletedRows);
    }

    /**
     * Admin hard delete: the account's learning data, billing records and the users row itself, so nothing of the
     * person remains (unlike {@link #purge}, which keeps an anonymous row). Not reversible. Content the account
     * authored for everyone (vocabulary, skill exercises) stays, without an author. The caller has checked that the
     * account owns no classroom data.
     * <p>
     * An account with billing history (payments, store subscriptions) keeps an anonymous row like {@link #purge}
     * instead: the payment records are needed for reconciliation and for Google Play notifications that still arrive
     * for its subscriptions, and they reference the users row.
     */
    @Transactional
    public void hardDelete(Long userId) {
        User user = userRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> ErrorCode.USER_NOT_FOUND.toException());
        int deletedRows = deletePersonalData(user);
        if (paymentTransactionRepository.existsByUserId(userId) || storeSubscriptionRepository.existsByUserId(userId)) {
            keepAnonymizedForBilling(user);
            log.info("Account deleted by admin, anonymous row kept for billing history: userId={}, deletedRows={}",
                    userId, deletedRows);
            return;
        }
        for (String sql : DELETE_ACCOUNT_RECORDS_SQL) {
            deletedRows += jdbcTemplate.update(sql, userId);
        }
        vocabularyRepository.clearCreatedBy(userId);
        userRepository.delete(user);
        userRepository.flush();

        log.info("Account hard-deleted by admin: userId={}, deletedRows={}", userId, deletedRows);
    }

    /** Billing records stay; the account's identity goes and any active entitlement is cancelled. */
    private void keepAnonymizedForBilling(User user) {
        jdbcTemplate.update("""
                UPDATE user_subscriptions
                   SET status = 'CANCELLED', updated_at = CURRENT_TIMESTAMP
                 WHERE user_id = ? AND status IN ('PENDING_PAYMENT', 'ACTIVE')
                """, user.getId());
        identityAnonymizer.anonymize(user);
        if (user.getDeletedAt() == null) {
            user.setDeletedAt(LocalDateTime.now());
        }
    }

    /** What both deletions share: the account's files and its learning data. Returns the rows deleted. */
    private int deletePersonalData(User user) {
        queueOwnedFilesForDeletion(user.getId(), user.getAvatarUrl());
        int deletedRows = 0;
        for (String sql : DELETE_PERSONAL_DATA_SQL) {
            deletedRows += jdbcTemplate.update(sql, user.getId());
        }
        return deletedRows;
    }

    private void queueOwnedFilesForDeletion(Long userId, String avatarUrl) {
        List<String> urls = jdbcTemplate.queryForList("""
                SELECT audio_url
                  FROM speaking_turns
                 WHERE audio_url IS NOT NULL
                   AND session_id IN (SELECT id FROM speaking_sessions WHERE student_id = ?)
                UNION
                SELECT audio_url
                  FROM pronunciation_practice_logs
                 WHERE audio_url IS NOT NULL AND student_id = ?
                UNION
                SELECT teacher_audio_comment_url
                  FROM assignment_submissions
                 WHERE teacher_audio_comment_url IS NOT NULL AND student_id = ?
                UNION
                SELECT url
                  FROM stored_files
                 WHERE url IS NOT NULL AND owner_id = ?
                """, String.class, userId, userId, userId, userId);
        if (avatarUrl != null && !avatarUrl.isBlank() && storedFileStore.isOwnedBy(avatarUrl, userId)) {
            urls.add(avatarUrl);
        }
        urls.stream()
                .filter(url -> url != null && !url.isBlank())
                .distinct()
                .forEach(storedFileStore::queueDeletionByUrl);
    }
}
