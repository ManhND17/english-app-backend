package com.example.english_app.audit;

import com.example.english_app.entity.enums.AdminAuditAction;
import com.example.english_app.service.admin.AdminAuditService;
import org.junit.jupiter.api.Test;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

class AdminAuditAspectTest {

    record SampleItem(Long id, String word, String cefrLevel) {
    }

    static class SampleService {
        @AdminAudited(
                action = AdminAuditAction.VOCABULARY_CREATED,
                targetId = "#result.id()",
                targetLabel = "#result.word()",
                detail = "'CEFR ' + #result.cefrLevel()")
        public SampleItem create(String word) {
            return new SampleItem(42L, word, "B1");
        }

        @AdminAudited(action = AdminAuditAction.VOCABULARY_DELETED, targetId = "#id")
        public void delete(Long id) {
            if (id < 0) {
                throw new IllegalArgumentException("invalid");
            }
        }
    }

    @Test
    void recordsActionWithEvaluatedSpelOnSuccess() {
        AdminAuditService auditService = mock(AdminAuditService.class);
        AspectJProxyFactory factory = new AspectJProxyFactory(new SampleService());
        factory.addAspect(new AdminAuditAspect(auditService));
        SampleService proxy = factory.getProxy();

        proxy.create("resilient");

        verify(auditService).record(AdminAuditAction.VOCABULARY_CREATED, 42L, "resilient", "CEFR B1");
    }

    @Test
    void recordsParameterIdOnVoidDelete() {
        AdminAuditService auditService = mock(AdminAuditService.class);
        AspectJProxyFactory factory = new AspectJProxyFactory(new SampleService());
        factory.addAspect(new AdminAuditAspect(auditService));
        SampleService proxy = factory.getProxy();

        proxy.delete(99L);

        verify(auditService).record(AdminAuditAction.VOCABULARY_DELETED, 99L, null, null);
    }

    @Test
    void doesNotRecordWhenMethodThrows() {
        AdminAuditService auditService = mock(AdminAuditService.class);
        AspectJProxyFactory factory = new AspectJProxyFactory(new SampleService());
        factory.addAspect(new AdminAuditAspect(auditService));
        SampleService proxy = factory.getProxy();

        assertThatThrownBy(() -> proxy.delete(-1L)).isInstanceOf(IllegalArgumentException.class);

        verifyNoInteractions(auditService);
    }
}
