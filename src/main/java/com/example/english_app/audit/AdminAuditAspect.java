package com.example.english_app.audit;

import com.example.english_app.service.admin.AdminAuditService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.AfterReturning;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.core.ParameterNameDiscoverer;
import org.springframework.expression.Expression;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.StandardEvaluationContext;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Aspect
@Component
@RequiredArgsConstructor
@Slf4j
public class AdminAuditAspect {

    private final AdminAuditService adminAuditService;
    private final ExpressionParser parser = new SpelExpressionParser();
    private final ParameterNameDiscoverer parameterNameDiscoverer = new DefaultParameterNameDiscoverer();
    private final Map<String, Expression> expressionCache = new ConcurrentHashMap<>();

    @AfterReturning(pointcut = "@annotation(audited)", returning = "result")
    public void afterReturning(JoinPoint joinPoint, AdminAudited audited, Object result) {
        try {
            StandardEvaluationContext context = buildContext(joinPoint, result);
            Long targetId = evaluateLong(audited.targetId(), context);
            String targetLabel = evaluateString(audited.targetLabel(), context);
            String detail = evaluateString(audited.detail(), context);
            adminAuditService.record(audited.action(), targetId, targetLabel, detail);
        } catch (Exception ex) {
            log.warn("Failed to record audit log for action {} on {}: {}",
                    audited.action(), joinPoint.getSignature().toShortString(), ex.getMessage());
        }
    }

    private StandardEvaluationContext buildContext(JoinPoint joinPoint, Object result) {
        StandardEvaluationContext context = new StandardEvaluationContext();
        Object[] args = joinPoint.getArgs();
        context.setVariable("args", args);
        context.setVariable("result", result);

        if (joinPoint.getSignature() instanceof MethodSignature signature) {
            Method method = signature.getMethod();
            String[] paramNames = parameterNameDiscoverer.getParameterNames(method);
            if (paramNames == null) {
                paramNames = signature.getParameterNames();
            }
            if (paramNames != null) {
                for (int i = 0; i < paramNames.length && i < args.length; i++) {
                    context.setVariable(paramNames[i], args[i]);
                }
            }
        }
        return context;
    }

    private Long evaluateLong(String expr, StandardEvaluationContext context) {
        Object value = evaluate(expr, context);
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value instanceof String str && StringUtils.hasText(str)) {
            try {
                return Long.parseLong(str.trim());
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    private String evaluateString(String expr, StandardEvaluationContext context) {
        Object value = evaluate(expr, context);
        if (value == null) {
            return null;
        }
        String str = value.toString().trim();
        return str.isEmpty() ? null : str;
    }

    private Object evaluate(String expr, StandardEvaluationContext context) {
        if (!StringUtils.hasText(expr)) {
            return null;
        }
        try {
            Expression parsed = expressionCache.computeIfAbsent(expr, parser::parseExpression);
            return parsed.getValue(context);
        } catch (Exception ex) {
            log.debug("Audit SpEL evaluation failed for expression '{}': {}", expr, ex.getMessage());
            return null;
        }
    }
}
