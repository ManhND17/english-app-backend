package com.example.english_app.service.adaptive.progress;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.dto.response.adaptive.ProgressSummaryResponse;
import com.example.english_app.entity.adaptive.LearnerProfile;
import com.example.english_app.entity.adaptive.LearnerProgressSnapshot;
import com.example.english_app.entity.adaptive.LearnerSkillState;
import com.example.english_app.entity.enums.LearnerEvidenceSource;
import com.example.english_app.entity.gamification.StudentStat;
import com.example.english_app.repository.adaptive.LearnerProgressSnapshotRepository;
import com.example.english_app.repository.adaptive.LearnerSkillStateRepository;
import com.example.english_app.repository.gamification.StudentStatRepository;
import com.example.english_app.service.adaptive.activity.StudyTimeService;
import com.example.english_app.service.adaptive.learner.LearnerProfileService;
import com.example.english_app.service.adaptive.milestone.MilestoneProgressService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Progress summary of F6: today, streak, weakest skills, and what changed over the last 7 days. */
@Service
@RequiredArgsConstructor
public class ProgressSummaryService {

    static final int COMPARE_DAYS = 7;
    /** Changes below this are noise of a single answer and are not shown. */
    static final BigDecimal MIN_CHANGE = new BigDecimal("0.50");

    private final LearnerProfileService profileService;
    private final LearnerSkillStateRepository skillRepository;
    private final LearnerProgressSnapshotRepository snapshotRepository;
    private final StudentStatRepository statRepository;
    private final StudyTimeService studyTimeService;
    private final CurrentRoadmapReader roadmapReader;
    private final ProgressSnapshotWriter snapshotWriter;
    private final MilestoneProgressService milestoneProgressService;

    /** Not read-only: a student who finished placement before Module 5 gets the profile created here. */
    @Transactional
    public ProgressSummaryResponse summary(Long studentId) {
        LearnerProfile profile = profileService.ensureProfile(studentId);
        LocalDate today = LocalDate.now(AppTimeZone.ZONE);
        List<LearnerSkillState> practised = skillRepository.findByStudentIdOrderBySkillAsc(studentId).stream()
                .filter(state -> state.getSource() == LearnerEvidenceSource.PRACTICE && state.getMastery() != null)
                .toList();
        Optional<CurrentRoadmapReader.Position> roadmapPosition = roadmapReader.read(studentId);
        StudentStat stat = statRepository.findByStudentId(studentId).orElse(null);

        return ProgressSummaryResponse.builder()
                .cefr(profile.getCefrLevel() == null ? null : profile.getCefrLevel().name())
                .overallMastery(profile.getOverallMastery())
                .currentRoadmap(roadmapPosition
                        .map(position -> new ProgressSummaryResponse.CurrentRoadmap(
                                position.roadmapVersion(), position.week(), position.moduleKey()))
                        .orElse(null))
                .today(studyTimeService.getStudyTime(studentId, 1).getToday())
                .streak(streak(stat, today))
                .focusSkills(practised.stream()
                        .sorted(Comparator.comparing(LearnerSkillState::getMastery))
                        .limit(2)
                        .map(state -> state.getSkill().name())
                        .toList())
                .changes(changes(studentId, today, practised))
                .nextMilestone(milestoneProgressService
                        .next(studentId, profile, practised, stat, roadmapPosition)
                        .orElse(null))
                .build();
    }

    private ProgressSummaryResponse.Streak streak(StudentStat stat, LocalDate today) {
        if (stat == null || stat.getLastActivityDate() == null) {
            return new ProgressSummaryResponse.Streak(0, false);
        }
        LocalDate last = stat.getLastActivityDate();
        // The stored streak is only reset at the next study day, so a missed day must be read as 0.
        boolean alive = !last.isBefore(today.minusDays(1));
        return new ProgressSummaryResponse.Streak(alive ? stat.getCurrentStreak() : 0, last.equals(today));
    }

    private ProgressSummaryResponse.Changes changes(Long studentId, LocalDate today, List<LearnerSkillState> practised) {
        Optional<LearnerProgressSnapshot> baseline = baseline(studentId, today);
        if (baseline.isEmpty()) {
            return new ProgressSummaryResponse.Changes(null, List.of());
        }
        Map<String, ProgressSnapshotWriter.SkillPoint> before = snapshotWriter.readSkills(baseline.get());
        List<ProgressSummaryResponse.SkillChange> changes = new ArrayList<>();
        for (LearnerSkillState state : practised) {
            ProgressSnapshotWriter.SkillPoint old = before.get(state.getSkill().name());
            if (old == null || old.mastery() == null) continue;
            BigDecimal delta = state.getMastery().subtract(old.mastery());
            if (delta.abs().compareTo(MIN_CHANGE) >= 0) {
                changes.add(new ProgressSummaryResponse.SkillChange(
                        state.getSkill().name(), old.mastery(), state.getMastery(), delta));
            }
        }
        changes.sort(Comparator.comparing((ProgressSummaryResponse.SkillChange change) -> change.delta().abs())
                .reversed());
        return new ProgressSummaryResponse.Changes(baseline.get().getSnapshotDate(), changes);
    }

    /**
     * The snapshot 7 days ago, or the latest before it; for a student who started less than a week ago, the
     * oldest snapshot before today. Today is never the baseline: it would always show no change.
     */
    Optional<LearnerProgressSnapshot> baseline(Long studentId, LocalDate today) {
        LocalDate weekAgo = today.minusDays(COMPARE_DAYS);
        return snapshotRepository.findFirstByStudentIdAndSnapshotDateLessThanEqualOrderBySnapshotDateDesc(studentId, weekAgo)
                .or(() -> snapshotRepository.findFirstByStudentIdAndSnapshotDateBetweenOrderBySnapshotDateAsc(
                        studentId, weekAgo.plusDays(1), today.minusDays(1)));
    }
}
