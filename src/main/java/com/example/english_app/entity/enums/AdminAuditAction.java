package com.example.english_app.entity.enums;

/** An admin or teacher action recorded in the audit log; each belongs to one kind of target. */
public enum AdminAuditAction {
    // Authentication (Admin & Teacher web portals)
    ADMIN_LOGIN(AdminAuditTarget.AUTH),
    TEACHER_LOGIN(AdminAuditTarget.AUTH),

    // Users
    USER_CREATED(AdminAuditTarget.USER),
    USER_UPDATED(AdminAuditTarget.USER),
    USER_ACTIVATED(AdminAuditTarget.USER),
    USER_DEACTIVATED(AdminAuditTarget.USER),
    USER_PASSWORD_RESET(AdminAuditTarget.USER),
    USER_DELETED(AdminAuditTarget.USER),

    // Subscriptions & Plans
    SUBSCRIPTION_GRANTED(AdminAuditTarget.SUBSCRIPTION),
    SUBSCRIPTION_CANCELLED(AdminAuditTarget.SUBSCRIPTION),
    PLAN_CREATED(AdminAuditTarget.SUBSCRIPTION_PLAN),
    PLAN_UPDATED(AdminAuditTarget.SUBSCRIPTION_PLAN),
    PLAN_DELETED(AdminAuditTarget.SUBSCRIPTION_PLAN),

    // Courses & Enrollments
    COURSE_CREATED(AdminAuditTarget.COURSE),
    COURSE_UPDATED(AdminAuditTarget.COURSE),
    COURSE_STATUS_CHANGED(AdminAuditTarget.COURSE),
    COURSE_ACTIVATED(AdminAuditTarget.COURSE),
    COURSE_DEACTIVATED(AdminAuditTarget.COURSE),
    COURSE_DELETED(AdminAuditTarget.COURSE),
    ENROLLMENT_APPROVED(AdminAuditTarget.ENROLLMENT_REQUEST),
    ENROLLMENT_REJECTED(AdminAuditTarget.ENROLLMENT_REQUEST),

    // Vocabulary & Topics
    VOCABULARY_CREATED(AdminAuditTarget.VOCABULARY),
    VOCABULARY_UPDATED(AdminAuditTarget.VOCABULARY),
    VOCABULARY_DELETED(AdminAuditTarget.VOCABULARY),
    VOCABULARY_APPROVED(AdminAuditTarget.VOCABULARY),
    VOCABULARY_REJECTED(AdminAuditTarget.VOCABULARY),
    VOCABULARY_BULK_REVIEWED(AdminAuditTarget.VOCABULARY),
    VOCABULARY_IMPORT_STARTED(AdminAuditTarget.VOCABULARY_IMPORT),
    VOCABULARY_IMPORT_RETRIED(AdminAuditTarget.VOCABULARY_IMPORT),
    TOPIC_CREATED(AdminAuditTarget.TOPIC),
    TOPIC_UPDATED(AdminAuditTarget.TOPIC),
    TOPIC_DELETED(AdminAuditTarget.TOPIC),

    // Placement Questions
    QUESTION_CREATED(AdminAuditTarget.QUESTION),
    QUESTION_UPDATED(AdminAuditTarget.QUESTION),
    QUESTION_STATUS_CHANGED(AdminAuditTarget.QUESTION),
    QUESTION_DELETED(AdminAuditTarget.QUESTION),

    // Skill Exercises
    SKILL_EXERCISE_CREATED(AdminAuditTarget.SKILL_EXERCISE),
    SKILL_EXERCISE_UPDATED(AdminAuditTarget.SKILL_EXERCISE),
    SKILL_EXERCISE_PUBLISHED(AdminAuditTarget.SKILL_EXERCISE),
    SKILL_EXERCISE_ARCHIVED(AdminAuditTarget.SKILL_EXERCISE),
    SKILL_EXERCISE_DELETED(AdminAuditTarget.SKILL_EXERCISE),

    // IPA Pronunciation
    IPA_PHONEME_UPDATED(AdminAuditTarget.IPA),
    IPA_EXAMPLE_CREATED(AdminAuditTarget.IPA),
    IPA_EXAMPLE_UPDATED(AdminAuditTarget.IPA),
    IPA_EXAMPLE_DELETED(AdminAuditTarget.IPA),
    IPA_MINIMAL_PAIR_CREATED(AdminAuditTarget.IPA),
    IPA_MINIMAL_PAIR_UPDATED(AdminAuditTarget.IPA),
    IPA_MINIMAL_PAIR_DELETED(AdminAuditTarget.IPA),
    IPA_RULE_CREATED(AdminAuditTarget.IPA),
    IPA_RULE_UPDATED(AdminAuditTarget.IPA),
    IPA_RULE_DELETED(AdminAuditTarget.IPA),

    // Speaking Scenarios
    SPEAKING_SCENARIO_CREATED(AdminAuditTarget.SPEAKING_SCENARIO),
    SPEAKING_SCENARIO_UPDATED(AdminAuditTarget.SPEAKING_SCENARIO),
    SPEAKING_SCENARIO_DELETED(AdminAuditTarget.SPEAKING_SCENARIO),
    SPEAKING_SCENARIO_APPROVED(AdminAuditTarget.SPEAKING_SCENARIO),
    SPEAKING_SCENARIO_REJECTED(AdminAuditTarget.SPEAKING_SCENARIO),

    // Announcements
    ANNOUNCEMENT_SENT(AdminAuditTarget.ANNOUNCEMENT),

    // Leaderboard
    LEADERBOARD_EXCLUDED(AdminAuditTarget.LEADERBOARD),
    LEADERBOARD_INCLUDED(AdminAuditTarget.LEADERBOARD);

    private final AdminAuditTarget target;

    AdminAuditAction(AdminAuditTarget target) {
        this.target = target;
    }

    public AdminAuditTarget target() {
        return target;
    }
}
