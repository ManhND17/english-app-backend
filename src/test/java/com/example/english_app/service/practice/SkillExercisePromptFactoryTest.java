package com.example.english_app.service.practice;

import com.example.english_app.dto.request.practice.SkillExerciseGenerateRequest;
import com.example.english_app.dto.response.practice.ExerciseContentIssueResponse;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.PracticeSkill;
import com.example.english_app.entity.practice.GrammarPoint;
import com.example.english_app.entity.vocabulary.Topic;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SkillExercisePromptFactoryTest {

    private final SkillExercisePromptFactory factory = new SkillExercisePromptFactory();
    private final Topic topic = Topic.builder()
            .id((short) 2)
            .nameEn("Daily life")
            .nameVi("Đời sống")
            .build();

    @Test
    void readingPromptContainsCefrWordRangeAndStrictItemRules() {
        String prompt = factory.initial(
                new SkillExerciseGenerateRequest(PracticeSkill.READING, CefrLevel.A1,
                        (short) 2, null, 1),
                topic,
                null,
                1);

        assertThat(prompt)
                .contains("56 to 104 words")
                .contains("MULTIPLE_CHOICE, TRUE_FALSE_NG, FILL_BLANK, MATCHING")
                .contains("Return ONLY one JSON object")
                .contains("topic_en=Daily life")
                .doesNotContain("ERROR_CORRECTION, ORDERING.");
    }

    @Test
    void listeningPromptDefersAudioAndConstrainsTranscript() {
        String prompt = factory.initial(
                new SkillExerciseGenerateRequest(PracticeSkill.LISTENING, CefrLevel.B1,
                        (short) 2, null, 1),
                topic,
                null,
                2);

        assertThat(prompt)
                .contains("75 to 300 words")
                .contains("server generates audio later")
                .contains("requested_variant=2");
    }

    @Test
    void grammarPromptUsesCuratedRuleAsReferenceData() {
        GrammarPoint grammarPoint = GrammarPoint.builder()
                .id((short) 7)
                .code("PRESENT_SIMPLE")
                .nameEn("Present simple")
                .nameVi("Hiện tại đơn")
                .summaryVi("Dùng cho thói quen và sự thật.")
                .cefrLevel(CefrLevel.A1)
                .build();

        String prompt = factory.initial(
                new SkillExerciseGenerateRequest(PracticeSkill.GRAMMAR, CefrLevel.A1,
                        null, (short) 7, 1),
                null,
                grammarPoint,
                1);

        assertThat(prompt)
                .contains("grammar_code=PRESENT_SIMPLE")
                .contains("canonical_rule_vi=Dùng cho thói quen và sự thật.")
                .contains("passage must be the exact canonical_rule_vi");
    }

    @Test
    void correctionPromptReturnsValidatorFeedbackToGemini() {
        String corrected = factory.correction("ORIGINAL", List.of(
                new ExerciseContentIssueResponse(
                        "MCQ_OPTIONS", "items.options", (short) 3, "Cần đúng bốn lựa chọn")));

        assertThat(corrected)
                .contains("ORIGINAL")
                .contains("CORRECTION ATTEMPT")
                .contains("MCQ_OPTIONS at items.options (item 3): Cần đúng bốn lựa chọn");
    }
}
