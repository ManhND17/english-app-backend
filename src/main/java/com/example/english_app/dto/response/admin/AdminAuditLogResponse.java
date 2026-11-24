package com.example.english_app.dto.response.admin;

import com.example.english_app.entity.enums.AdminAuditAction;
import com.example.english_app.entity.enums.AdminAuditTarget;

import java.time.LocalDateTime;

/**
 * @param actorId     null for an action by the system or by an account deleted since
 * @param targetLabel a user target's current name (null once deleted), or the course or plan name when recorded
 */
public record AdminAuditLogResponse(long id, LocalDateTime createdAt, Long actorId, String actorName,
                                    AdminAuditAction action, AdminAuditTarget targetType, Long targetId,
                                    String targetLabel, String detail) {
}
