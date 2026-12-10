package com.example.english_app.service.adaptive.recommendation;

import com.example.english_app.entity.course.Assignment;
import com.example.english_app.entity.course.Course;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.PracticeSkill;
import com.example.english_app.entity.practice.GrammarPoint;
import com.example.english_app.entity.practice.SkillExercise;
import com.example.english_app.entity.speaking.SpeakingScenario;
import com.example.english_app.entity.vocabulary.Topic;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TodayPlanWordingTest {

    @Test
    void listsTheFirstFiveWordsAndMarksTheRest() {
        assertThat(TodayPlanWording.wordList(List.of("one", "two", "three", "four", "five", "six")))
                .isEqualTo("Gồm các từ: one, two, three, four, five…");
        assertThat(TodayPlanWording.wordList(List.of("one", "two"))).isEqualTo("Gồm các từ: one, two");
        assertThat(TodayPlanWording.wordList(List.of())).isNull();
    }

    @Test
    void describesAnExerciseBySkillSubjectAndLevel() {
        SkillExercise reading = new SkillExercise();
        reading.setSkill(PracticeSkill.READING);
        reading.setCefrLevel(CefrLevel.A2);
        Topic travel = new Topic();
        travel.setNameVi("Du lịch");
        reading.setTopic(travel);
        SkillExercise grammar = new SkillExercise();
        grammar.setSkill(PracticeSkill.GRAMMAR);
        grammar.setCefrLevel(CefrLevel.B1);
        grammar.setTopic(travel);
        GrammarPoint point = new GrammarPoint();
        point.setNameVi("Thì hiện tại hoàn thành");
        grammar.setGrammarPoint(point);

        assertThat(TodayPlanWording.exercise(reading)).isEqualTo("Đọc hiểu · Du lịch · A2");
        assertThat(TodayPlanWording.exercise(grammar)).isEqualTo("Ngữ pháp · Thì hiện tại hoàn thành · B1");
    }

    @Test
    void describesAnAssignmentByCourseAndDeadline() {
        Course course = new Course();
        course.setName("IELTS 5.0");
        Assignment assignment = new Assignment();
        assignment.setCourse(course);
        assignment.setDeadlineAt(LocalDateTime.of(2026, 12, 9, 21, 30));

        assertThat(TodayPlanWording.assignment(assignment)).isEqualTo("Khóa IELTS 5.0 · hạn 21:30 09/12");
    }

    @Test
    void shortensALongScenarioContext() {
        SpeakingScenario scenario = new SpeakingScenario();
        scenario.setContextDescription("a".repeat(200));

        assertThat(TodayPlanWording.scenario(scenario)).hasSize(160).endsWith("…");
        scenario.setContextDescription(" ");
        assertThat(TodayPlanWording.scenario(scenario)).isNull();
    }
}
