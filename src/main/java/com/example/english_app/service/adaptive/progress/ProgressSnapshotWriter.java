package com.example.english_app.service.adaptive.progress;

import com.example.english_app.entity.adaptive.LearnerProfile;
import com.example.english_app.entity.adaptive.LearnerProgressSnapshot;
import com.example.english_app.entity.adaptive.LearnerSkillState;
import com.example.english_app.entity.adaptive.StudentDailyActivity;
import com.example.english_app.entity.gamification.StudentStat;
import com.example.english_app.repository.adaptive.LearnerProfileRepository;
import com.example.english_app.repository.adaptive.LearnerProgressSnapshotRepository;
import com.example.english_app.repository.adaptive.LearnerSkillStateRepository;
import com.example.english_app.repository.adaptive.StudentDailyActivityRepository;
import com.example.english_app.repository.gamification.StudentStatRepository;
import com.example.english_app.util.StreakCalculator;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Writes the snapshot of one study day from the current learner state. Every column is overwritten, never
 * accumulated, so processing an event again or running the reconcile job again gives the same row.
 */
@Service
@RequiredArgsConstructor
public class ProgressSnapshotWriter {

    /** Skill value stored in the snapshot's {@code skills} JSON. */
    public record SkillPoint(BigDecimal mastery, BigDecimal confidence, String source) {
    }

    private static final TypeReference<LinkedHashMap<String, SkillPoint>> SKILLS = new TypeReference<>() {
    };

    private final LearnerProgressSnapshotRepository snapshotRepository;
    private final LearnerProfileRepository profileRepository;
    private final LearnerSkillStateRepository skillRepository;
    private final StudentDailyActivityRepository activityRepository;
    private final StudentStatRepository statRepository;
    private final CurrentRoadmapReader roadmapReader;
    private final ObjectMapper objectMapper;

    @Transactional
    public LearnerProgressSnapshot write(Long studentId, LocalDate date) {
        LearnerProgressSnapshot snapshot = snapshotRepository.findByStudentIdAndSnapshotDate(studentId, date)
                .orElseGet(() -> LearnerProgressSnapshot.builder().studentId(studentId).snapshotDate(date).build());

        Optional<LearnerProfile> profile = profileRepository.findById(studentId);
        snapshot.setCefrLevel(profile.map(LearnerProfile::getCefrLevel).orElse(null));
        snapshot.setOverallMastery(profile.map(LearnerProfile::getOverallMastery).orElse(null));
        snapshot.setSkills(encode(skills(studentId)));

        Optional<StudentDailyActivity> activity = activityRepository.findByStudentIdAndActivityDate(studentId, date);
        snapshot.setMeasuredSeconds(activity.map(StudentDailyActivity::getMeasuredSeconds).orElse(0));
        snapshot.setEstimatedSeconds(activity.map(StudentDailyActivity::getEstimatedSeconds).orElse(0));
        snapshot.setActivityCount(activity.map(StudentDailyActivity::getActivityCount).orElse(0));

        snapshot.setCurrentStreak(statRepository.findByStudentId(studentId)
                .map(stat -> StreakCalculator.activeStreak(stat, date)).orElse(0));

        Optional<CurrentRoadmapReader.Position> roadmap = roadmapReader.read(studentId);
        snapshot.setRoadmapVersion(roadmap.map(CurrentRoadmapReader.Position::roadmapVersion).orElse(null));
        snapshot.setRoadmapWeek(roadmap.map(CurrentRoadmapReader.Position::week).orElse(null));
        snapshot.setCompletedModules(roadmap.map(CurrentRoadmapReader.Position::completedModules).orElse(null));
        snapshot.setTotalModules(roadmap.map(CurrentRoadmapReader.Position::totalModules).orElse(null));

        snapshot.setUpdatedAt(LocalDateTime.now());
        return snapshotRepository.save(snapshot);
    }

    public Map<String, SkillPoint> readSkills(LearnerProgressSnapshot snapshot) {
        try {
            return objectMapper.readValue(snapshot.getSkills(), SKILLS);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Stored progress snapshot skills cannot be read", e);
        }
    }

    private Map<String, SkillPoint> skills(Long studentId) {
        Map<String, SkillPoint> skills = new LinkedHashMap<>();
        for (LearnerSkillState state : skillRepository.findByStudentIdOrderBySkillAsc(studentId)) {
            skills.put(state.getSkill().name(), new SkillPoint(state.getMastery(), state.getConfidence(),
                    state.getSource() == null ? null : state.getSource().name()));
        }
        return skills;
    }

    private String encode(Map<String, SkillPoint> skills) {
        try {
            return objectMapper.writeValueAsString(skills);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Progress snapshot skills cannot be written", e);
        }
    }
}
