package com.example.english_app.repository.adaptive;

import com.example.english_app.entity.adaptive.LearnerSkillState;
import com.example.english_app.entity.enums.LearnerSkill;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface LearnerSkillStateRepository extends JpaRepository<LearnerSkillState, Long> {

    List<LearnerSkillState> findByStudentIdOrderBySkillAsc(Long studentId);

    Optional<LearnerSkillState> findByStudentIdAndSkill(Long studentId, LearnerSkill skill);

    interface SkillAverage {
        LearnerSkill getSkill();

        Double getMastery();
    }

    /** Average mastery of all learners per skill: where thin evidence of one learner is pulled towards. */
    @Query("select s.skill as skill, avg(s.mastery) as mastery from LearnerSkillState s "
            + "where s.mastery is not null group by s.skill")
    List<SkillAverage> averageMasteryBySkill();
}
