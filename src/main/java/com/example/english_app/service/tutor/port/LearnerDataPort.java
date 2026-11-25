package com.example.english_app.service.tutor.port;

import java.util.List;
import java.util.Map;

/** Learning data of one student for the tutor's prompt. Always the authenticated student's own id. */
public interface LearnerDataPort {

    record SkillLevel(String skill, double mastery) {
    }

    record GrammarErrors(String code, String name, int wrong, int total) {
    }

    record Mistake(long exerciseId, String exerciseTitle, String grammarCode, String question, String answer,
            String correctAnswer) {
    }

    record HardWord(long vocabularyId, String word, int incorrectCount) {
    }

    record PlanItem(String title, String status) {
    }

    record LearnerSnapshot(
            String cefr,
            Double overallMastery,
            List<SkillLevel> weakestSkills,
            List<GrammarErrors> grammarErrors,
            List<Mistake> recentMistakes,
            Map<String, Integer> wordsByStatus,
            int wordsDue,
            List<HardWord> hardestWords,
            List<PlanItem> todayPlan) {
    }

    LearnerSnapshot snapshot(long studentId);
}
