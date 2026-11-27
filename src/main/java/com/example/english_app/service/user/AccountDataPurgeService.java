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
            "DELETE FROM course_students WHERE student_id = ?",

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

            "DELETE FROM course_assessments WHERE student_id = ?",
            "DELETE FROM placement_pronunciation_submissions WHERE session_id IN "
                    + "(SELECT id FROM placement_test_sessions WHERE student_id = ?)",
            "DELETE FROM placement_test_answers WHERE session_id IN "
                    + "(SELECT id FROM placement_test_sessions WHERE student_id = ?)",
            "DELETE FROM placement_test_sessions WHERE student_id = ?",
            "DELETE FROM roadmap_generation_jobs WHERE student_id = ?",
            "DELETE FROM roadmap_module_progress WHERE student_id = ?",
            "DELETE FROM roadmap_versions WHERE student_id = ?",
            "DELETE FROM student_onboarding WHERE student_id = ?",

            "DELETE FROM recommendation_events WHERE student_id = ?",
            "DELETE FROM today_plans WHERE student_id = ?",
            "DELETE FROM student_daily_activity WHERE student_id = ?",
            "DELETE FROM learner_milestones WHERE student_id = ?",
            "DELETE FROM learner_progress_snapshots WHERE student_id = ?",
            "DELETE FROM knowledge_states WHERE student_id = ?",
            "DELETE FROM learner_skill_states WHERE student_id = ?",
            "DELETE FROM learner_profiles WHERE student_id = ?",
            "DELETE FROM learning_events WHERE student_id = ?",

            "DELETE FROM minigame_results WHERE student_id = ?",
            "DELETE FROM minigame_rounds WHERE student_id = ?",
            "DELETE FROM vocabulary_review_sessions WHERE student_id = ?",
            "DELETE FROM student_vocabulary_progress WHERE student_id = ?",
            "DELETE FROM pronunciation_practice_logs WHERE student_id = ?",
            "DELETE FROM skill_exercise_attempts WHERE student_id = ?",
            "DELETE FROM student_phoneme_bookmarks WHERE student_id = ?",
            "DELETE FROM daily_goals WHERE student_id = ?",
            "DELETE FROM xp_transactions WHERE student_id = ?",
            "DELETE FROM student_stats WHERE student_id = ?",
            "DELETE FROM failed_jobs WHERE student_id = ?",
            "DELETE FROM idempotency_keys WHERE user_id = ?",
            "DELETE FROM leaderboard_snapshot_entries WHERE user_id = ?",
            "DELETE FROM leaderboard_exclusions WHERE user_id = ?",
            "DELETE FROM league_members WHERE user_id = ?",
            "DELETE FROM league_user_tiers WHERE user_id = ?",
            "DELETE FROM ai_limit_hits WHERE user_id = ?",
            // Messages, attachments and their chunks go with the conversation (ON DELETE CASCADE).
            "DELETE FROM ai_conversation WHERE user_id = ?"
    );

    private static final List<String> DELETE_ACCOUNT_RECORDS_SQL = List.of(
            "DELETE FROM payment_transactions WHERE user_id = ?",
            "DELETE FROM store_orders WHERE user_id = ?",
            "DELETE FROM store_subscriptions WHERE user_id = ?",
            "DELETE FROM user_subscriptions WHERE user_id = ?",
            "DELETE FROM account_deletion_requests WHERE user_id = ?"
    );

    private final UserRepository userRepository;
    private final VocabularyRepository vocabularyRepository;
    private final JdbcTemplate jdbcTemplate;
    private final StoredFileStore storedFileStore;
    private final AccountIdentityAnonymizer identityAnonymizer;
    private final PaymentTransactionRepository paymentTransactionRepository;
    private final StoreSubscriptionRepository storeSubscriptionRepository;

    public static List<String> hardDeleteStatements() {
        return java.util.stream.Stream.concat(DELETE_PERSONAL_DATA_SQL.stream(), DELETE_ACCOUNT_RECORDS_SQL.stream())
                .toList();
    }

    @Transactional
    public void purge(Long userId) {
        User user = userRepository.findByIdForUpdate(userId)
                .orElseThrow(ErrorCode.USER_NOT_FOUND::toException);
        if (user.getDeletedAt() != null) {
            return;
        }
        if (!Role.STUDENT.equals(user.getRole())) {
            throw ErrorCode.ACCESS_DENIED.toException();
        }

        int deletedRows = deletePersonalData(user);
        keepAnonymizedForBilling(user);

        log.info("Account data purge completed: userId={}, deletedRows={}", userId, deletedRows);
    }

    @Transactional
    public void hardDelete(Long userId) {
        // Lock active admins in id order before locking target row to match AdminUserService lock order.
        List<Long> lockedActiveAdmins = userRepository.lockActiveIdsByRole(Role.ADMIN);
        User user = userRepository.findByIdForUpdate(userId)
                .orElseThrow(ErrorCode.USER_NOT_FOUND::toException);
        if (Role.ADMIN.equals(user.getRole())
                && Boolean.TRUE.equals(user.getIsActive())
                && user.getDeletedAt() == null
                && lockedActiveAdmins.size() <= 1) {
            throw ErrorCode.CANNOT_DEACTIVATE_LAST_ADMIN.toException();
        }
        int deletedRows = deletePersonalData(user);
        // Retain anonymized row when billing records exist to preserve payment reconciliation and Play webhook FK integrity.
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
