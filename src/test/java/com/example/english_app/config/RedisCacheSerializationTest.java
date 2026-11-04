package com.example.english_app.config;

import com.example.english_app.dto.response.classroom.TeacherDashboardResponses.*;
import com.example.english_app.dto.response.classroom.*;
import com.example.english_app.dto.response.QuestionBankStatsResponse;
import com.example.english_app.dto.response.subscription.AdminSubscriptionSummaryResponse;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.ModuleType;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.enums.Skill;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.jsontype.BasicPolymorphicTypeValidator;
import com.fasterxml.jackson.databind.jsontype.PolymorphicTypeValidator;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.Test;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.data.redis.serializer.GenericJackson2JsonRedisSerializer;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RedisCacheSerializationTest {

    @Test
    void testSerializationWithRecordsAndLists() {
        ObjectMapper objectMapper = new ObjectMapper();
        objectMapper.registerModule(new JavaTimeModule());
        objectMapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

        PolymorphicTypeValidator ptv = BasicPolymorphicTypeValidator.builder()
                .allowIfBaseType(Object.class)
                .build();
        objectMapper.activateDefaultTyping(ptv, ObjectMapper.DefaultTyping.EVERYTHING, JsonTypeInfo.As.PROPERTY);

        GenericJackson2JsonRedisSerializer serializer = new GenericJackson2JsonRedisSerializer(objectMapper);

        // 1. List of records
        List<ActivityDay> activityDays = List.of(
                new ActivityDay(LocalDate.of(2026, 11, 4), 5, 3, 2, 60)
        );
        byte[] bytes = serializer.serialize(activityDays);
        Object deserialized = serializer.deserialize(bytes);

        assertThat(deserialized).isInstanceOf(List.class);
        List<?> list = (List<?>) deserialized;
        assertThat(list.get(0)).isInstanceOf(ActivityDay.class);
        ActivityDay day = (ActivityDay) list.get(0);
        assertThat(day.date()).isEqualTo(LocalDate.of(2026, 11, 4));
        assertThat(day.submitted()).isEqualTo(5);

        // 2. ScoreDistribution with inner lists and LocalDate
        ScoreDistribution dist = new ScoreDistribution(
                LocalDate.of(2026, 10, 1),
                LocalDate.of(2026, 11, 1),
                List.of(new ScoreBucket(0, 49, 10)),
                10,
                5,
                75,
                70
        );
        byte[] distBytes = serializer.serialize(dist);
        Object distObj = serializer.deserialize(distBytes);
        assertThat(distObj).isInstanceOf(ScoreDistribution.class);
        ScoreDistribution distResult = (ScoreDistribution) distObj;
        assertThat(distResult.from()).isEqualTo(LocalDate.of(2026, 10, 1));
        assertThat(distResult.buckets().get(0)).isInstanceOf(ScoreBucket.class);

        // 3. CommonMistakes
        CommonMistakes mistakes = new CommonMistakes(
                List.of(new WordMistake(1L, "apple", "qua tao", 2, 5, 3)),
                List.of(new PhonemeWeakness("/i:/", 70, 10))
        );
        byte[] mistBytes = serializer.serialize(mistakes);
        Object mistObj = serializer.deserialize(mistBytes);
        assertThat(mistObj).isInstanceOf(CommonMistakes.class);

        // 4. AtRiskStudent list
        List<AtRiskStudent> atRisk = List.of(
                new AtRiskStudent(101L, "Nguyen Van A", null, 1L, "IELTS", AtRiskReason.LOW_SCORE, 45)
        );
        byte[] atRiskBytes = serializer.serialize(atRisk);
        Object atRiskObj = serializer.deserialize(atRiskBytes);
        assertThat(atRiskObj).isInstanceOf(List.class);
        assertThat(((List<?>) atRiskObj).get(0)).isInstanceOf(AtRiskStudent.class);

        // 5. RecentActivity list
        List<RecentActivity> recent = List.of(
                new RecentActivity(ActivityType.SUBMITTED, "Nguyen Van A", 1L, "IELTS", "HW 1", LocalDateTime.now())
        );
        byte[] recentBytes = serializer.serialize(recent);
        Object recentObj = serializer.deserialize(recentBytes);
        assertThat(recentObj).isInstanceOf(List.class);
        assertThat(((List<?>) recentObj).get(0)).isInstanceOf(RecentActivity.class);

        // 6. SkillSummary list
        List<SkillSummary> skills = List.of(
                new SkillSummary(ModuleType.VOCABULARY, 80, 75, 12L)
        );
        byte[] skillsBytes = serializer.serialize(skills);
        Object skillsObj = serializer.deserialize(skillsBytes);
        assertThat(skillsObj).isInstanceOf(List.class);
        assertThat(((List<?>) skillsObj).get(0)).isInstanceOf(SkillSummary.class);

        // 7. AdminSubscriptionSummaryResponse
        AdminSubscriptionSummaryResponse subSummary = new AdminSubscriptionSummaryResponse(
                50L,
                java.util.Map.of(PlanName.PREMIUM, 30L, PlanName.PRO_MAX, 20L),
                5L,
                7,
                15L
        );
        byte[] subBytes = serializer.serialize(subSummary);
        Object subObj = serializer.deserialize(subBytes);
        assertThat(subObj).isInstanceOf(AdminSubscriptionSummaryResponse.class);
        AdminSubscriptionSummaryResponse subResult = (AdminSubscriptionSummaryResponse) subObj;
        assertThat(subResult.activeLearners()).isEqualTo(50L);
        assertThat(subResult.activeByPlan().get(PlanName.PREMIUM)).isEqualTo(30L);

        // 8. QuestionBankStatsResponse
        QuestionBankStatsResponse qStats = QuestionBankStatsResponse.builder()
                .totalActive(100L)
                .totalInactive(20L)
                .byLevel(java.util.Map.of(CefrLevel.B1, 40L))
                .bySkill(java.util.Map.of(Skill.READING, 50L))
                .breakdown(List.of(QuestionBankStatsResponse.CellStat.builder()
                        .cefrLevel(CefrLevel.B1)
                        .skill(Skill.READING)
                        .activeCount(40L)
                        .inactiveCount(5L)
                        .build()))
                .build();
        byte[] qBytes = serializer.serialize(qStats);
        Object qObj = serializer.deserialize(qBytes);
        assertThat(qObj).isInstanceOf(QuestionBankStatsResponse.class);
        QuestionBankStatsResponse qResult = (QuestionBankStatsResponse) qObj;
        assertThat(qResult.getTotalActive()).isEqualTo(100L);
        assertThat(qResult.getBreakdown().get(0).getActiveCount()).isEqualTo(40L);

        // 9. CourseSummary list
        CourseTeacherResponse teacherResp = CourseTeacherResponse.builder()
                .id(1L)
                .fullName("Teacher 1")
                .email("teacher1@example.com")
                .build();
        CourseResponse courseResp = CourseResponse.builder()
                .id(10L)
                .name("English 101")
                .teacher(teacherResp)
                .requiredPlan(PlanName.PREMIUM)
                .cefrTarget(CefrLevel.B1)
                .startDate(LocalDate.of(2026, 1, 1))
                .isActive(true)
                .build();
        AssignmentSubmissionStatsResponse stats = AssignmentSubmissionStatsResponse.builder()
                .activeStudents(20L)
                .submittedCount(15L)
                .lateCount(2L)
                .gradedCount(10L)
                .notSubmittedCount(5L)
                .build();
        AssignmentResponse assignmentResp = AssignmentResponse.builder()
                .id(100L)
                .courseId(10L)
                .title("Unit 1 Homework")
                .moduleType(ModuleType.VOCABULARY)
                .submissionStats(stats)
                .build();
        List<CourseSummary> summaries = List.of(
                new CourseSummary(courseResp, 25L, 20L, List.of(assignmentResp), 5L)
        );
        byte[] summariesBytes = serializer.serialize(summaries);
        Object summariesObj = serializer.deserialize(summariesBytes);
        assertThat(summariesObj).isInstanceOf(List.class);
        List<?> sumList = (List<?>) summariesObj;
        assertThat(sumList.get(0)).isInstanceOf(CourseSummary.class);
        CourseSummary actualSummary = (CourseSummary) sumList.get(0);
        assertThat(actualSummary.course().getName()).isEqualTo("English 101");
        assertThat(actualSummary.course().getTeacher().getFullName()).isEqualTo("Teacher 1");
        assertThat(actualSummary.totalStudents()).isEqualTo(25L);
        assertThat(actualSummary.activeStudents()).isEqualTo(20L);
        assertThat(actualSummary.pendingGrading()).isEqualTo(5L);
        assertThat(actualSummary.assignments()).hasSize(1);
        assertThat(actualSummary.assignments().get(0).getTitle()).isEqualTo("Unit 1 Homework");
        assertThat(actualSummary.assignments().get(0).getSubmissionStats().getSubmittedCount()).isEqualTo(15L);
    }

    @Test
    void testCacheErrorHandlerGracefulFallback() {
        RedisConfig config = new RedisConfig();
        CacheErrorHandler handler = config.errorHandler();
        assertThat(handler).isNotNull();

        // Ensure calling error handlers does not throw exceptions (graceful fallback)
        handler.handleCacheGetError(new RuntimeException("Redis connection timed out"), null, "sample-key");
        handler.handleCachePutError(new RuntimeException("Redis connection refused"), null, "sample-key", "value");
        handler.handleCacheEvictError(new RuntimeException("Redis cluster down"), null, "sample-key");
        handler.handleCacheClearError(new RuntimeException("Redis cluster down"), null);
    }
}
