package com.example.english_app.entity.enums;

/** An admin action recorded in the audit log; each belongs to one kind of target. */
public enum AdminAuditAction {
    USER_CREATED(AdminAuditTarget.USER),
    USER_UPDATED(AdminAuditTarget.USER),
    USER_ACTIVATED(AdminAuditTarget.USER),
    USER_DEACTIVATED(AdminAuditTarget.USER),
    USER_PASSWORD_RESET(AdminAuditTarget.USER),
    USER_DELETED(AdminAuditTarget.USER),
    SUBSCRIPTION_GRANTED(AdminAuditTarget.SUBSCRIPTION),
    SUBSCRIPTION_CANCELLED(AdminAuditTarget.SUBSCRIPTION),
    COURSE_CREATED(AdminAuditTarget.COURSE),
    COURSE_UPDATED(AdminAuditTarget.COURSE),
    COURSE_STATUS_CHANGED(AdminAuditTarget.COURSE),
    COURSE_ACTIVATED(AdminAuditTarget.COURSE),
    COURSE_DEACTIVATED(AdminAuditTarget.COURSE),
    COURSE_DELETED(AdminAuditTarget.COURSE),
    ENROLLMENT_APPROVED(AdminAuditTarget.ENROLLMENT_REQUEST),
    ENROLLMENT_REJECTED(AdminAuditTarget.ENROLLMENT_REQUEST);

    private final AdminAuditTarget target;

    AdminAuditAction(AdminAuditTarget target) {
        this.target = target;
    }

    public AdminAuditTarget target() {
        return target;
    }
}
