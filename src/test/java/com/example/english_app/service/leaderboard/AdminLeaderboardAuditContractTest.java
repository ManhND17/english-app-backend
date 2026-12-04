package com.example.english_app.service.leaderboard;

import com.example.english_app.audit.AdminAudited;
import com.example.english_app.entity.enums.AdminAuditAction;
import com.example.english_app.entity.enums.AdminAuditTarget;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AdminLeaderboardAuditContractTest {

    @Test
    void excludingAStudentIsRecordedInTheAdminAuditLog() throws NoSuchMethodException {
        AdminAudited audited = AdminLeaderboardService.class
                .getMethod("exclude", Long.class, Long.class, String.class).getAnnotation(AdminAudited.class);

        assertThat(audited.action()).isEqualTo(AdminAuditAction.LEADERBOARD_EXCLUDED);
        assertThat(audited.targetId()).isEqualTo("#userId");
        assertThat(audited.action().target()).isEqualTo(AdminAuditTarget.LEADERBOARD);
    }

    @Test
    void liftingAnExclusionIsRecordedToo() throws NoSuchMethodException {
        AdminAudited audited = AdminLeaderboardService.class
                .getMethod("include", Long.class, Long.class).getAnnotation(AdminAudited.class);

        assertThat(audited.action()).isEqualTo(AdminAuditAction.LEADERBOARD_INCLUDED);
        assertThat(audited.targetId()).isEqualTo("#userId");
    }
}
