package com.example.english_app.dto.request.practice;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.PracticeSkill;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.List;
import com.example.english_app.entity.enums.ContentScope;

public record SkillExerciseUpsertRequest(
        @NotNull(message = "Kỹ năng không được để trống")
        PracticeSkill skill,

        @NotNull(message = "Trình độ CEFR không được để trống")
        CefrLevel cefrLevel,

        Short topicId,

        Short grammarPointId,

        @NotBlank(message = "Tiêu đề bài luyện không được để trống")
        @Size(max = 200, message = "Tiêu đề bài luyện tối đa 200 ký tự")
        String title,

        String passage,

        String transcript,

        @Size(max = 500, message = "URL audio tối đa 500 ký tự")
        String audioUrl,

        @Positive(message = "Thời lượng audio phải lớn hơn 0")
        Short audioDurationSeconds,

        @NotNull(message = "Thời gian dự kiến không được để trống")
        @Min(value = 1, message = "Thời gian dự kiến phải từ 1 đến 30 phút")
        @Max(value = 30, message = "Thời gian dự kiến phải từ 1 đến 30 phút")
        Short estimatedMinutes,

        Long lockVersion,

        @NotNull(message = "Danh sách câu hỏi không được để trống")
        List<@NotNull(message = "Câu hỏi không được để trống") @Valid SkillExerciseItemRequest> items,

        /** SYSTEM = shared library (default), COURSE = course library. Not sent = unchanged on update. */
        ContentScope contentScope) {

    public SkillExerciseUpsertRequest(PracticeSkill skill, CefrLevel cefrLevel, Short topicId, Short grammarPointId,
            String title, String passage, String transcript, String audioUrl, Short audioDurationSeconds,
            Short estimatedMinutes, Long lockVersion, List<SkillExerciseItemRequest> items) {
        this(skill, cefrLevel, topicId, grammarPointId, title, passage, transcript, audioUrl, audioDurationSeconds,
                estimatedMinutes, lockVersion, items, null);
    }
}
