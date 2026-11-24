package com.example.english_app.audit;

import com.example.english_app.entity.enums.AdminAuditAction;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Declares that a successful method invocation should be recorded in {@code admin_audit_logs}.
 *
 * <p>SpEL expressions in {@link #targetId()}, {@link #targetLabel()}, and {@link #detail()} can reference
 * method parameter names (e.g. {@code #id}, {@code #request.word}), {@code #result} (the return value),
 * and {@code #args} (the raw argument array).
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface AdminAudited {

    AdminAuditAction action();

    /** SpEL expression evaluating to a Number/Long target id. */
    String targetId() default "";

    /** SpEL expression evaluating to a String target label (non-personal data). */
    String targetLabel() default "";

    /** SpEL expression evaluating to a String detail message. */
    String detail() default "";
}
