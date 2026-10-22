package com.example.english_app.service.practice;

import com.example.english_app.entity.practice.SkillExercise;
import jakarta.persistence.Column;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Version;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SkillExerciseFoundationMappingTest {

    @Test
    void entityMapsTheV90ConcurrencyAuditAndTimestampColumns() throws Exception {
        var lockVersion = SkillExercise.class.getDeclaredField("lockVersion");
        var publishedBy = SkillExercise.class.getDeclaredField("publishedBy");
        var createdAt = SkillExercise.class.getDeclaredField("createdAt");
        var updatedAt = SkillExercise.class.getDeclaredField("updatedAt");

        assertThat(lockVersion.getAnnotation(Version.class)).isNotNull();
        assertThat(lockVersion.getAnnotation(Column.class).name()).isEqualTo("lock_version");
        assertThat(SkillExercise.builder().build().getLockVersion()).isNull();
        assertThat(new SkillExercise().getLockVersion()).isNull();
        assertThat(publishedBy.getAnnotation(JoinColumn.class).name()).isEqualTo("published_by");
        assertThat(createdAt.getAnnotation(CreationTimestamp.class)).isNotNull();
        assertThat(createdAt.getAnnotation(Column.class).updatable()).isFalse();
        assertThat(updatedAt.getAnnotation(UpdateTimestamp.class)).isNotNull();
    }
}
