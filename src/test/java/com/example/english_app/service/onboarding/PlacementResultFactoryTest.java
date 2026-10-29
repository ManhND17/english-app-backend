package com.example.english_app.service.onboarding;

import com.example.english_app.dto.response.PlacementResultResponse;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.Skill;
import com.example.english_app.entity.onboarding.PlacementTestAnswer;
import com.example.english_app.entity.question.Question;
import com.example.english_app.service.onboarding.PlacementResultFactory.SkillScores;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Unit tests cho PlacementResultFactory.
 *
 * <p>PlacementResultFactory là pure function — không có Spring context, không có DB.
 * Tất cả tests đều chạy nhanh (< 1ms mỗi test) mà không cần @SpringBootTest.
 */
@DisplayName("PlacementResultFactory")
class PlacementResultFactoryTest {

    private PlacementResultFactory factory;

    @BeforeEach
    void setUp() {
        factory = new PlacementResultFactory(new ObjectMapper());
    }

    // ─── calculateSkillScore ─────────────────────────────────────────────────

    @Nested
    @DisplayName("calculateSkillScore()")
    class CalculateSkillScore {

        @Test
        @DisplayName("null list → trả về 0")
        void nullList_returns0() {
            assertThat(factory.calculateSkillScore(null)).isEqualTo((short) 0);
        }

        @Test
        @DisplayName("empty list → trả về 0")
        void emptyList_returns0() {
            assertThat(factory.calculateSkillScore(List.of())).isEqualTo((short) 0);
        }

        @Test
        @DisplayName("100% đúng → trả về 100")
        void allCorrect_returns100() {
            List<PlacementTestAnswer> answers = List.of(
                    answer(true), answer(true), answer(true)
            );
            assertThat(factory.calculateSkillScore(answers)).isEqualTo((short) 100);
        }

        @Test
        @DisplayName("0% đúng → trả về 0")
        void allWrong_returns0() {
            List<PlacementTestAnswer> answers = List.of(
                    answer(false), answer(false)
            );
            assertThat(factory.calculateSkillScore(answers)).isEqualTo((short) 0);
        }

        @Test
        @DisplayName("2/3 đúng → trả về 67 (làm tròn)")
        void twoThirdsCorrect_returns67() {
            List<PlacementTestAnswer> answers = List.of(
                    answer(true), answer(true), answer(false)
            );
            assertThat(factory.calculateSkillScore(answers)).isEqualTo((short) 67);
        }

        @Test
        @DisplayName("1/2 đúng → trả về 50 (chính xác)")
        void halfCorrect_returns50() {
            List<PlacementTestAnswer> answers = List.of(
                    answer(true), answer(false)
            );
            assertThat(factory.calculateSkillScore(answers)).isEqualTo((short) 50);
        }
    }

    // ─── calculateAllSkills ──────────────────────────────────────────────────

    @Nested
    @DisplayName("calculateAllSkills()")
    class CalculateAllSkills {

        @Test
        @DisplayName("group đúng theo Skill — vocab/grammar/reading/listening/pronunciation")
        void groupsBySkillCorrectly() {
            List<PlacementTestAnswer> answers = List.of(
                    answerWithSkill(true,  Skill.VOCABULARY),
                    answerWithSkill(false, Skill.VOCABULARY),   // vocab = 50
                    answerWithSkill(true,  Skill.GRAMMAR),       // grammar = 100
                    answerWithSkill(true,  Skill.READING),       // reading = 100
                    answerWithSkill(false, Skill.LISTENING),     // listening = 0
                    answerWithSkill(true,  Skill.PRONUNCIATION)  // pronunciation = 100
            );

            SkillScores scores = factory.calculateAllSkills(answers);

            assertThat(scores.getVocab()).isEqualTo((short) 50);
            assertThat(scores.getGrammar()).isEqualTo((short) 100);
            assertThat(scores.getReading()).isEqualTo((short) 100);
            assertThat(scores.getListening()).isEqualTo((short) 0);
            assertThat(scores.getPronunciation()).isEqualTo((short) 100);
        }

        @Test
        @DisplayName("kỹ năng không có câu hỏi nào → điểm = 0")
        void missingSkill_returns0() {
            // Chỉ có VOCABULARY, không có GRAMMAR
            List<PlacementTestAnswer> answers = List.of(
                    answerWithSkill(true, Skill.VOCABULARY)
            );

            SkillScores scores = factory.calculateAllSkills(answers);

            assertThat(scores.getGrammar()).isEqualTo((short) 0);
            assertThat(scores.getReading()).isEqualTo((short) 0);
            assertThat(scores.getListening()).isEqualTo((short) 0);
            assertThat(scores.getPronunciation()).isEqualTo((short) 0);
        }

        @Test
        @DisplayName("[Bug fix] answer có question=null → không NPE, bị lọc bỏ")
        void nullQuestion_doesNotThrowNPE() {
            // Scenario: câu 8-9 CAT early-stop, có answer orphan (question bị xóa khỏi DB)
            PlacementTestAnswer orphan = mock(PlacementTestAnswer.class);
            when(orphan.getIsCorrect()).thenReturn(true);
            when(orphan.getQuestion()).thenReturn(null); // ← orphan answer

            List<PlacementTestAnswer> answers = List.of(
                    answerWithSkill(true, Skill.VOCABULARY),
                    orphan  // ← phải được lọc bỏ, không NPE
            );

            // Không nên throw NullPointerException
            SkillScores scores = factory.calculateAllSkills(answers);
            assertThat(scores.getVocab()).isEqualTo((short) 100); // orphan không ảnh hưởng
        }

        @Test
        @DisplayName("[Bug fix] question.skill=null → không NPE, bị lọc bỏ")
        void nullSkillInQuestion_doesNotThrowNPE() {
            // Scenario: pronunciation question trong DB chưa set field 'skill'
            PlacementTestAnswer badAnswer = mock(PlacementTestAnswer.class);
            Question badQuestion = mock(Question.class);
            when(badQuestion.getSkill()).thenReturn(null); // ← skill chưa set
            when(badAnswer.getQuestion()).thenReturn(badQuestion);
            when(badAnswer.getIsCorrect()).thenReturn(true);

            List<PlacementTestAnswer> answers = List.of(
                    answerWithSkill(false, Skill.GRAMMAR),
                    badAnswer  // ← phải được lọc bỏ
            );

            SkillScores scores = factory.calculateAllSkills(answers);
            assertThat(scores.getGrammar()).isEqualTo((short) 0);
            // badAnswer không tính vào bất kỳ skill nào
        }
    }

    // ─── buildResponse ───────────────────────────────────────────────────────

    @Nested
    @DisplayName("buildResponse()")
    class BuildResponse {

        @Test
        @DisplayName("map đúng totalQuestions và correctAnswers")
        void mapsCountsCorrectly() {
            List<PlacementTestAnswer> answers = List.of(
                    answer(true), answer(true), answer(false)
            );
            SkillScores scores = SkillScores.builder()
                    .vocab((short) 80).grammar((short) 60)
                    .reading((short) 70).listening((short) 50).pronunciation((short) 90)
                    .build();

            PlacementResultResponse resp = factory.buildResponse(
                    CefrLevel.B1, scores, answers, null, false);

            assertThat(resp.getTotalQuestions()).isEqualTo(3);
            assertThat(resp.getCorrectAnswers()).isEqualTo(2);
        }

        @Test
        @DisplayName("cefrLevel khớp với enum name")
        void cefrLevelMapped() {
            PlacementResultResponse resp = factory.buildResponse(
                    CefrLevel.A2, emptyScores(), List.of(), null, false);

            assertThat(resp.getCefrLevel()).isEqualTo("A2");
        }

        @Test
        @DisplayName("roadmapGenerated = false khi roadmapJson = null")
        void roadmapGeneratedFalse_whenNull() {
            PlacementResultResponse resp = factory.buildResponse(
                    CefrLevel.B1, emptyScores(), List.of(), null, false);

            assertThat(resp.isRoadmapGenerated()).isFalse();
            assertThat(resp.getSuggestedModules()).isNotEmpty(); // fallback modules
        }

        @Test
        @DisplayName("strengths chứa tối đa 3 kỹ năng cao nhất")
        void strengthsTopThree() {
            SkillScores scores = SkillScores.builder()
                    .vocab((short) 90).grammar((short) 80).reading((short) 70)
                    .listening((short) 40).pronunciation((short) 20)
                    .build();

            PlacementResultResponse resp = factory.buildResponse(
                    CefrLevel.B2, scores, List.of(), null, false);

            assertThat(resp.getStrengths()).hasSize(3);
            assertThat(resp.getStrengths().get(0)).isEqualTo("Từ vựng"); // highest
        }

        @Test
        @DisplayName("weaknesses chứa tối đa 3 kỹ năng thấp nhất")
        void weaknessesBottomThree() {
            SkillScores scores = SkillScores.builder()
                    .vocab((short) 90).grammar((short) 80).reading((short) 70)
                    .listening((short) 40).pronunciation((short) 20)
                    .build();

            PlacementResultResponse resp = factory.buildResponse(
                    CefrLevel.B2, scores, List.of(), null, false);

            assertThat(resp.getWeaknesses()).hasSize(3);
            assertThat(resp.getWeaknesses().get(0)).isEqualTo("Phát âm"); // lowest
        }

        @Test
        @DisplayName("message không null với mọi CefrLevel")
        void messageNotNullForAllLevels() {
            for (CefrLevel level : CefrLevel.values()) {
                PlacementResultResponse resp = factory.buildResponse(
                        level, emptyScores(), List.of(), null, false);
                assertThat(resp.getMessage())
                        .as("message for level %s", level)
                        .isNotBlank();
                assertThat(resp.getCefrDescription())
                        .as("description for level %s", level)
                        .isNotBlank();
            }
        }

        @Test
        @DisplayName("suggestedModules fallback đúng theo level A1/A2")
        void suggestedModules_A1Fallback() {
            PlacementResultResponse resp = factory.buildResponse(
                    CefrLevel.A1, emptyScores(), List.of(), null, false);

            assertThat(resp.getSuggestedModules())
                    .containsExactly("Từ vựng cơ bản", "Phát âm IPA nền", "Speaking cơ bản");
        }

        @Test
        @DisplayName("radarChartData chứa đủ 5 key tiếng Việt")
        void radarChartHasFiveVietnameseKeys() {
            PlacementResultResponse resp = factory.buildResponse(
                    CefrLevel.B1, emptyScores(), List.of(), null, false);

            Map<String, Short> radar = resp.getRadarChartData();
            assertThat(radar).containsKeys("Từ vựng", "Ngữ pháp", "Đọc hiểu", "Nghe", "Phát âm");
        }

        @Test
        @DisplayName("buildResponse với skillCefrs chứa skills map với 5 skills")
        void buildResponseWithSkillCefrsPopulatesSkillsMap() {
            Map<Skill, CefrLevel> skillCefrs = Map.of(
                    Skill.VOCABULARY, CefrLevel.B2,
                    Skill.GRAMMAR, CefrLevel.B1,
                    Skill.READING, CefrLevel.B2,
                    Skill.LISTENING, CefrLevel.A2,
                    Skill.PRONUNCIATION, CefrLevel.B1
            );
            SkillScores scores = SkillScores.builder()
                    .vocab((short) 75).grammar((short) 50)
                    .reading((short) 75).listening((short) 25).pronunciation((short) 50)
                    .build();

            PlacementResultResponse resp = factory.buildResponse(
                    CefrLevel.B1, skillCefrs, scores, List.of(), null, false);

            assertThat(resp.getSkills()).hasSize(5);
            assertThat(resp.getSkills().get("VOCABULARY").getCefr()).isEqualTo("B2");
            assertThat(resp.getSkills().get("VOCABULARY").getScore()).isEqualTo((short) 75);
            assertThat(resp.getSkills().get("LISTENING").getCefr()).isEqualTo("A2");
            assertThat(resp.getSkills().get("LISTENING").getScore()).isEqualTo((short) 25);
        }

        @Test
        @DisplayName("Skipped placement không tạo strengths/weaknesses giả từ điểm sàn")
        void skippedPlacementHasDedicatedAssessmentMetadata() {
            SkillScores scores = SkillScores.builder()
                    .vocab((short) 20).grammar((short) 20)
                    .reading((short) 20).listening((short) 20).pronunciation((short) 20)
                    .build();

            PlacementResultResponse response = factory.buildResponse(
                    CefrLevel.A1,
                    scores,
                    List.of(),
                    null,
                    false,
                    true);

            assertThat(response.getAssessmentType()).isEqualTo("SKIPPED_PLACEMENT");
            assertThat(response.getStrengths()).isEmpty();
            assertThat(response.getWeaknesses()).isEmpty();
            assertThat(response.getDiagnosticTips()).hasSize(1);
        }
    }

    // ─── calculateFinalCefrMedian ────────────────────────────────────────────

    @Nested
    @DisplayName("calculateFinalCefrMedian()")
    class CalculateFinalCefrMedian {

        @Test
        @DisplayName("Tính median đúng cho [A2, B1, B1, B2, B2] -> B1")
        void median_A2_B1_B1_B2_B2_returnsB1() {
            Map<Skill, CefrLevel> skillCefrs = Map.of(
                    Skill.VOCABULARY, CefrLevel.B2,
                    Skill.GRAMMAR, CefrLevel.B1,
                    Skill.READING, CefrLevel.B2,
                    Skill.LISTENING, CefrLevel.A2,
                    Skill.PRONUNCIATION, CefrLevel.B1
            );
            assertThat(factory.calculateFinalCefrMedian(skillCefrs)).isEqualTo(CefrLevel.B1);
        }

        @Test
        @DisplayName("Tính median đúng cho [A1, A1, C1, C1, C1] -> C1")
        void median_A1_A1_C1_C1_C1_returnsC1() {
            Map<Skill, CefrLevel> skillCefrs = Map.of(
                    Skill.VOCABULARY, CefrLevel.C1,
                    Skill.GRAMMAR, CefrLevel.C1,
                    Skill.READING, CefrLevel.C1,
                    Skill.LISTENING, CefrLevel.A1,
                    Skill.PRONUNCIATION, CefrLevel.A1
            );
            assertThat(factory.calculateFinalCefrMedian(skillCefrs)).isEqualTo(CefrLevel.C1);
        }

        @Test
        @DisplayName("Tính median đúng cho [A1, A2, B1, B2, C1] -> B1")
        void median_A1_A2_B1_B2_C1_returnsB1() {
            Map<Skill, CefrLevel> skillCefrs = Map.of(
                    Skill.VOCABULARY, CefrLevel.A1,
                    Skill.GRAMMAR, CefrLevel.A2,
                    Skill.READING, CefrLevel.B1,
                    Skill.LISTENING, CefrLevel.B2,
                    Skill.PRONUNCIATION, CefrLevel.C1
            );
            assertThat(factory.calculateFinalCefrMedian(skillCefrs)).isEqualTo(CefrLevel.B1);
        }

        @Test
        @DisplayName("null hoặc empty map -> fallback A2")
        void nullOrEmpty_returnsA2() {
            assertThat(factory.calculateFinalCefrMedian(null)).isEqualTo(CefrLevel.A2);
            assertThat(factory.calculateFinalCefrMedian(Map.of())).isEqualTo(CefrLevel.A2);
        }
    }

    // ─── Helpers ─────────────────────────────────────────────────────────────

    private PlacementTestAnswer answer(boolean isCorrect) {
        PlacementTestAnswer a = mock(PlacementTestAnswer.class);
        when(a.getIsCorrect()).thenReturn(isCorrect);
        return a;
    }

    private PlacementTestAnswer answerWithSkill(boolean isCorrect, Skill skill) {
        PlacementTestAnswer a = mock(PlacementTestAnswer.class);
        when(a.getIsCorrect()).thenReturn(isCorrect);
        when(a.getPronunciationOverallScore()).thenReturn(null);
        Question q = mock(Question.class);
        when(q.getSkill()).thenReturn(skill);
        when(a.getQuestion()).thenReturn(q);
        return a;
    }

    private SkillScores emptyScores() {
        return SkillScores.builder()
                .vocab((short) 0).grammar((short) 0)
                .reading((short) 0).listening((short) 0).pronunciation((short) 0)
                .build();
    }

    @Test
    void buildResponseWithNullSkillScoresDoesNotThrowNpe() {
        SkillScores nullScores = SkillScores.builder().build();
        assertThatCode(() ->
                factory.buildResponse(CefrLevel.A1, Map.of(), nullScores, List.of(), "{}", false))
                .doesNotThrowAnyException();
    }
}
