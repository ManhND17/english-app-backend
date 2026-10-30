package com.example.english_app.service.assessment;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.util.List;

/**
 * The prompt for the AI feedback (spec §5.3 "Gửi gì cho AI"): only aggregated numbers and the strengths / weaknesses
 * the backend already chose, plus the student's given name and goal. Never email, phone, answers, recordings or
 * test questions. The AI only words the conclusions.
 */
public final class FinalFeedbackPromptBuilder {

    private FinalFeedbackPromptBuilder() {
    }

    /** The data part of the prompt; FinalFeedbackValidator checks the reply's numbers against it. */
    public static ObjectNode data(ObjectMapper objectMapper, String givenName, String learningGoal,
                                  List<String> surveyFocusSkills, JsonNode skills, String cefrBefore, String cefrAfter) {
        ObjectNode data = objectMapper.createObjectNode();
        data.put("name", givenName);
        if (learningGoal != null) data.put("learningGoal", learningGoal);
        ArrayNode focus = data.putArray("chosenFocusSkills");
        surveyFocusSkills.forEach(focus::add);
        data.set("roadmap", skills.path("overview"));
        ObjectNode cefr = data.putObject("overallCefr");
        if (cefrBefore != null) cefr.put("before", cefrBefore);
        cefr.put("after", cefrAfter);
        ArrayNode rows = data.putArray("skills");
        skills.path("items").forEach(item -> {
            ObjectNode row = rows.addObject();
            item.fields().forEachRemaining(field -> row.set(field.getKey(), field.getValue()));
        });
        data.set("strengths", skills.path("strengths"));
        data.set("weaknesses", skills.path("weaknesses"));
        return data;
    }

    public static String prompt(ObjectNode data) {
        return """
                You write the feedback of an English learner's end-of-course report in a learning app for Vietnamese \
                learners. The backend has already measured everything and chosen the strengths and weaknesses; your \
                job is only to put them into encouraging, specific Vietnamese.

                DATA (JSON):
                %s

                Field notes: cefrBefore/After = CEFR level before the course (placement test) and now; scoreBefore/After \
                = 0-100; levelGain = CEFR steps gained; practiceScore = average practice score during the course; \
                evidence = number of practice attempts; lowEvidence = too little practice to be sure; detail = weak \
                spots (forgotten words, low phonemes, question types answered wrong). inTest=false means the skill was \
                not in the test (speaking): mention it only as practice. A missing "before" means the learner skipped \
                the placement test: do not talk about progress then.

                Reply with ONLY this JSON object, no markdown:
                {"summary": "...", "strengths": [{"skill": "...", "text": "..."}], \
                "weaknesses": [{"skill": "...", "text": "...", "advice": "..."}]}

                Rules:
                - Vietnamese, address the learner as "bạn" (you may use the name once).
                - summary: 2 to 4 sentences about overall progress and effort.
                - strengths: exactly one entry per skill in DATA.strengths, same order; weaknesses: exactly one entry per \
                skill in DATA.weaknesses, same order. Use the skill codes as given. No other skills.
                - Each text and advice at most 200 characters. Each advice is one concrete thing to do in the app \
                (e.g. làm bài Nghe ở mục Luyện kỹ năng, luyện âm /θ/ ở mục Phát âm IPA, ôn từ đến hạn).
                - Use only numbers and levels that appear in DATA. Never invent figures.
                """.formatted(data.toPrettyString());
    }
}
