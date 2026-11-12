package com.example.english_app.service.onboarding;

import com.example.english_app.dto.response.roadmap.RoadmapModule;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RoadmapMilestoneTextTest {

    @Test
    void namesEveryTopicSkillAndAddsSupportSkillsLast() {
        String text = RoadmapMilestoneText.description("Âm nhạc & Nhạc cụ", modules(
                "IPA_PRONUNCIATION", "SPEAKING", "GRAMMAR", "VOCABULARY", "READING", "LISTENING"));

        assertThat(text).isEqualTo(
                "Thành thạo từ vựng, nghe hiểu, đọc hiểu và giao tiếp trong chủ đề Âm nhạc & Nhạc cụ."
                        + " Củng cố thêm ngữ pháp và phát âm.");
    }

    @Test
    void describesAStageWithOnlyVocabulary() {
        assertThat(RoadmapMilestoneText.description("Đi khám bệnh", modules("VOCABULARY")))
                .isEqualTo("Thành thạo từ vựng trong chủ đề Đi khám bệnh.");
    }

    @Test
    void joinsTwoSkillsWithoutComma() {
        assertThat(RoadmapMilestoneText.description("Du lịch", modules("VOCABULARY", "LISTENING")))
                .isEqualTo("Thành thạo từ vựng và nghe hiểu trong chủ đề Du lịch.");
    }

    @Test
    void describesAStageWithoutTopicSkillsByItsSupportSkills() {
        assertThat(RoadmapMilestoneText.description("Du lịch", modules("IPA_PRONUNCIATION")))
                .isEqualTo("Củng cố phát âm làm nền tảng cho các chặng tiếp theo.");
    }

    @Test
    void fallsBackToTheTopicWhenNoModuleTypeIsKnown() {
        assertThat(RoadmapMilestoneText.description("Du lịch", modules("SOMETHING_NEW")))
                .isEqualTo("Học và luyện tập chủ đề Du lịch.");
    }

    private static List<RoadmapModule> modules(String... types) {
        return java.util.Arrays.stream(types)
                .map(type -> RoadmapModule.builder().type(type).build())
                .toList();
    }
}
