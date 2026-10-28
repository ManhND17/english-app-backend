package com.example.english_app.service.assessment;

import com.example.english_app.entity.assessment.CourseAssessment;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.CourseAssessmentStatus;
import com.example.english_app.entity.enums.Skill;
import com.example.english_app.entity.onboarding.StudentOnboarding;
import com.example.english_app.repository.assessment.CourseAssessmentRepository;
import com.example.english_app.repository.onboarding.OnboardingRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * First version of the report: stores before / after per skill so the final test can be built and tried end to end.
 * The full numbers (practice, evidence, overview), ranking, recommendation and feedback come with the report work
 * (final_assessment_design.md §4, §5); until then {@code recommendation} is empty and no feedback is written.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class FinalAssessmentServiceImpl implements FinalAssessmentService {

    private final CourseAssessmentRepository assessmentRepository;
    private final OnboardingRepository onboardingRepository;
    private final ObjectMapper objectMapper;

    @Override
    public CourseAssessment createPending(Long studentId, int roadmapVersion, Long sessionId, SessionScore score) {
        StudentOnboarding onboarding = onboardingRepository.findByStudentId(studentId).orElse(null);
        boolean placementSkipped = onboarding == null || Boolean.TRUE.equals(onboarding.getIsPlacementSkipped());

        ArrayNode items = objectMapper.createArrayNode();
        for (Skill skill : Skill.values()) {
            ObjectNode item = items.addObject()
                    .put("skill", skill.name())
                    .put("inTest", true)
                    .put("cefrAfter", score.skillCefrs().get(skill).name())
                    .put("scoreAfter", score.score(skill));
            if (!placementSkipped) {
                item.put("cefrBefore", nameOf(placementCefr(onboarding, skill)));
                item.put("scoreBefore", placementScore(onboarding, skill));
            }
        }

        return assessmentRepository.saveAndFlush(CourseAssessment.builder()
                .studentId(studentId)
                .roadmapVersion(roadmapVersion)
                .sessionId(sessionId)
                .status(CourseAssessmentStatus.PENDING)
                .placementSkipped(placementSkipped)
                .cefrBefore(placementSkipped ? null : onboarding.getPlacementCefrLevel())
                .cefrAfter(score.overall())
                .skills(skillsJson(items))
                .recommendation("{}")
                .completedAt(LocalDateTime.now())
                .build());
    }

    @Override
    public CourseAssessment createSkipped(Long studentId, int roadmapVersion, CefrLevel currentLevel) {
        return assessmentRepository.saveAndFlush(CourseAssessment.builder()
                .studentId(studentId)
                .roadmapVersion(roadmapVersion)
                .status(CourseAssessmentStatus.READY)
                .skipped(true)
                .cefrAfter(currentLevel)
                .skills(skillsJson(objectMapper.createArrayNode()))
                .recommendation("{}")
                .completedAt(LocalDateTime.now())
                .build());
    }

    private String skillsJson(ArrayNode items) {
        ObjectNode root = objectMapper.createObjectNode();
        root.set("items", items);
        return root.toString();
    }

    private static String nameOf(CefrLevel level) {
        return level == null ? null : level.name();
    }

    private static CefrLevel placementCefr(StudentOnboarding onboarding, Skill skill) {
        return switch (skill) {
            case VOCABULARY -> onboarding.getPlacementVocabCefr();
            case GRAMMAR -> onboarding.getPlacementGrammarCefr();
            case READING -> onboarding.getPlacementReadingCefr();
            case LISTENING -> onboarding.getPlacementListeningCefr();
            case PRONUNCIATION -> onboarding.getPlacementPronunciationCefr();
        };
    }

    private static Short placementScore(StudentOnboarding onboarding, Skill skill) {
        return switch (skill) {
            case VOCABULARY -> onboarding.getPlacementVocabScore();
            case GRAMMAR -> onboarding.getPlacementGrammarScore();
            case READING -> onboarding.getPlacementReadingScore();
            case LISTENING -> onboarding.getPlacementListeningScore();
            case PRONUNCIATION -> onboarding.getPlacementPronunciationScore();
        };
    }
}
