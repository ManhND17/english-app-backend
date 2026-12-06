package com.example.english_app.service.adaptive.roadmap;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.config.AdaptiveRoadmapProperties;
import com.example.english_app.dto.response.roadmap.RoadmapCheckpointInfo;
import com.example.english_app.dto.response.roadmap.RoadmapCheckpointResponse;
import com.example.english_app.dto.response.roadmap.RoadmapMilestone;
import com.example.english_app.entity.adaptive.RoadmapStageCheckpoint;
import com.example.english_app.entity.enums.RoadmapCheckpointState;
import com.example.english_app.entity.enums.RoadmapCheckpointStatus;
import com.example.english_app.entity.onboarding.StudentOnboarding;
import com.example.english_app.entity.vocabulary.Vocabulary;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.adaptive.RoadmapStageCheckpointRepository;
import com.example.english_app.repository.adaptive.TodayPlanRepository;
import com.example.english_app.repository.onboarding.OnboardingRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.repository.vocabulary.VocabularyRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The quiz that closes a roadmap stage: one question per word of the stage (up to the configured number), the word
 * shown with four Vietnamese meanings taken from the stage. Passing it unlocks the next stage.
 */
@Service
@RequiredArgsConstructor
public class RoadmapCheckpointService {

    public static final int OPTIONS = 4;

    private final OnboardingRepository onboardingRepository;
    private final UserRepository userRepository;
    private final RoadmapProgressService progressService;
    private final RoadmapStageCheckpointRepository checkpointRepository;
    private final VocabularyRepository vocabularyRepository;
    private final TodayPlanRepository todayPlanRepository;
    private final AdaptiveRoadmapProperties properties;
    private final ObjectMapper objectMapper;
    private final Random random = new Random();

    /** Returns the stage's unsubmitted attempt, or starts one once every lesson of the stage is done. */
    @Transactional
    public RoadmapCheckpointResponse start(Long studentId, int weekNumber) {
        userRepository.findByIdForUpdate(studentId).orElseThrow(() -> ErrorCode.USER_NOT_FOUND.toException());
        StudentOnboarding onboarding = onboardingRepository.findByStudentId(studentId)
                .orElseThrow(() -> ErrorCode.ROADMAP_NOT_GENERATED.toException());
        if (onboarding.getRoadmapJson() == null) throw ErrorCode.ROADMAP_NOT_GENERATED.toException();
        int roadmapVersion = roadmapVersion(onboarding);

        var open = checkpointRepository.findFirstByStudentIdAndRoadmapVersionAndWeekNumberAndStatus(
                studentId, roadmapVersion, weekNumber, RoadmapCheckpointStatus.IN_PROGRESS);
        if (open.isPresent()) return response(open.get());

        RoadmapMilestone stage = progressService.compute(onboarding).progress().getMilestones().stream()
                .filter(milestone -> milestone.getWeekNumber() == weekNumber)
                .findFirst()
                .orElseThrow(() -> ErrorCode.ROADMAP_CHECKPOINT_NOT_AVAILABLE.toException());
        RoadmapCheckpointInfo info = stage.getCheckpoint();
        if (info == null || info.getState() != RoadmapCheckpointState.AVAILABLE || !Boolean.TRUE.equals(stage.getAccessible())) {
            throw ErrorCode.ROADMAP_CHECKPOINT_NOT_AVAILABLE.toException();
        }

        ArrayNode questions = questions(RoadmapProgressService.checkpointWordIds(stage), info.getQuestionCount());
        if (questions.isEmpty()) throw ErrorCode.ROADMAP_CHECKPOINT_NOT_AVAILABLE.toException();
        RoadmapStageCheckpoint checkpoint = checkpointRepository.save(RoadmapStageCheckpoint.builder()
                .studentId(studentId)
                .roadmapVersion(roadmapVersion)
                .weekNumber(weekNumber)
                .questions(questions)
                .status(RoadmapCheckpointStatus.IN_PROGRESS)
                .totalCount(questions.size())
                .passPercent(properties.getCheckpoint().getPassPercent())
                .createdAt(LocalDateTime.now(AppTimeZone.ZONE))
                .build());
        return response(checkpoint);
    }

    @Transactional
    public RoadmapCheckpointResponse submit(Long studentId, Long checkpointId, List<Integer> answers) {
        RoadmapStageCheckpoint checkpoint = checkpointRepository.findForUpdate(checkpointId, studentId)
                .orElseThrow(() -> ErrorCode.ROADMAP_CHECKPOINT_NOT_FOUND.toException());
        if (checkpoint.getStatus() != RoadmapCheckpointStatus.IN_PROGRESS) {
            throw ErrorCode.ROADMAP_CHECKPOINT_ALREADY_SUBMITTED.toException();
        }
        if (answers.size() != checkpoint.getTotalCount()) {
            throw ErrorCode.ROADMAP_CHECKPOINT_ANSWERS_MISMATCH.toException();
        }
        int correct = 0;
        for (int index = 0; index < answers.size(); index++) {
            if (Objects.equals(answers.get(index), checkpoint.getQuestions().get(index).path("answer").asInt())) {
                correct++;
            }
        }
        int score = Math.round(correct * 100f / checkpoint.getTotalCount());
        LocalDateTime now = LocalDateTime.now(AppTimeZone.ZONE);
        ArrayNode chosen = objectMapper.createArrayNode();
        answers.forEach(answer -> {
            if (answer == null) chosen.addNull();
            else chosen.add(answer);
        });
        checkpoint.setAnswers(chosen);
        checkpoint.setCorrectCount(correct);
        checkpoint.setScorePercent(score);
        checkpoint.setStatus(score >= checkpoint.getPassPercent()
                ? RoadmapCheckpointStatus.PASSED
                : RoadmapCheckpointStatus.FAILED);
        checkpoint.setSubmittedAt(now);
        if (checkpoint.getStatus() == RoadmapCheckpointStatus.PASSED) {
            // Marks the checkpoint item done; the next stage joins today's plan unless a day was offered today.
            todayPlanRepository.markDirty(studentId, now.toLocalDate(), now);
        }
        return response(checkpointRepository.save(checkpoint));
    }

    /**
     * Word, IPA and audio of each picked word with its meaning among three others from the stage; meanings of words
     * of the same level from other topics fill in when the stage has too few different ones.
     */
    private ArrayNode questions(List<Long> wordIds, int count) {
        Map<Long, Vocabulary> words = vocabularyRepository.findAllById(wordIds).stream()
                .filter(word -> word.getDefinitionVi() != null && !word.getDefinitionVi().isBlank())
                .collect(Collectors.toMap(Vocabulary::getId, Function.identity()));
        List<Vocabulary> pool = wordIds.stream().map(words::get).filter(Objects::nonNull).toList();
        Set<String> stageMeanings = pool.stream().map(word -> word.getDefinitionVi().trim())
                .collect(Collectors.toCollection(LinkedHashSet::new));
        List<String> otherMeanings = stageMeanings.size() < OPTIONS && !pool.isEmpty()
                ? meaningsFromOtherTopics(pool.getFirst())
                : List.of();
        List<Vocabulary> asked = new ArrayList<>(pool);
        Collections.shuffle(asked, random);
        ArrayNode questions = objectMapper.createArrayNode();
        for (Vocabulary word : asked) {
            if (questions.size() == count) break;
            String meaning = word.getDefinitionVi().trim();
            List<String> distractors = distinctOtherThan(meaning, stageMeanings);
            Collections.shuffle(distractors, random);
            if (distractors.size() < OPTIONS - 1) {
                distinctOtherThan(meaning, otherMeanings).stream()
                        .filter(other -> distractors.stream().noneMatch(other::equalsIgnoreCase))
                        .forEach(distractors::add);
            }
            if (distractors.size() < OPTIONS - 1) continue;
            List<String> options = new ArrayList<>(distractors.subList(0, OPTIONS - 1));
            int answer = random.nextInt(OPTIONS);
            options.add(answer, word.getDefinitionVi().trim());
            ObjectNode question = questions.addObject()
                    .put("vocabularyId", word.getId())
                    .put("word", word.getWord())
                    .put("ipa", word.getIpaTranscription())
                    .put("audioUrl", word.getAudioUsUrl())
                    .put("answer", answer);
            ArrayNode optionNodes = question.putArray("options");
            options.forEach(optionNodes::add);
        }
        return questions;
    }

    private static List<String> distinctOtherThan(String meaning, Collection<String> meanings) {
        return new ArrayList<>(meanings.stream()
                .map(String::trim)
                .filter(other -> !other.isBlank() && !other.equalsIgnoreCase(meaning))
                .collect(Collectors.toCollection(LinkedHashSet::new)));
    }

    private List<String> meaningsFromOtherTopics(Vocabulary word) {
        if (word.getCefrLevel() == null || word.getTopic() == null) return List.of();
        return vocabularyRepository.findDistractorsByCefr(word.getCefrLevel(), word.getTopic().getId(),
                        PageRequest.of(0, OPTIONS * 2)).stream()
                .map(Vocabulary::getDefinitionVi)
                .filter(Objects::nonNull)
                .toList();
    }

    private RoadmapCheckpointResponse response(RoadmapStageCheckpoint checkpoint) {
        boolean submitted = checkpoint.getStatus() != RoadmapCheckpointStatus.IN_PROGRESS;
        List<RoadmapCheckpointResponse.Question> questions = new ArrayList<>();
        JsonNode stored = checkpoint.getQuestions();
        for (int index = 0; index < stored.size(); index++) {
            JsonNode question = stored.get(index);
            Integer chosen = submitted && checkpoint.getAnswers() != null && !checkpoint.getAnswers().path(index).isNull()
                    ? checkpoint.getAnswers().path(index).asInt()
                    : null;
            int answer = question.path("answer").asInt();
            List<String> options = new ArrayList<>();
            question.path("options").forEach(option -> options.add(option.asText()));
            questions.add(RoadmapCheckpointResponse.Question.builder()
                    .index(index)
                    .vocabularyId(question.path("vocabularyId").asLong())
                    .word(question.path("word").asText())
                    .ipa(question.path("ipa").asText(null))
                    .audioUrl(question.path("audioUrl").asText(null))
                    .options(options)
                    .correctOption(submitted ? answer : null)
                    .chosenOption(chosen)
                    .correct(submitted ? Objects.equals(chosen, answer) : null)
                    .build());
        }
        return RoadmapCheckpointResponse.builder()
                .checkpointId(checkpoint.getId())
                .roadmapVersion(checkpoint.getRoadmapVersion())
                .weekNumber(checkpoint.getWeekNumber())
                .status(checkpoint.getStatus())
                .totalCount(checkpoint.getTotalCount())
                .passPercent(checkpoint.getPassPercent())
                .correctCount(checkpoint.getCorrectCount())
                .scorePercent(checkpoint.getScorePercent())
                .passed(submitted ? checkpoint.getStatus() == RoadmapCheckpointStatus.PASSED : null)
                .submittedAt(checkpoint.getSubmittedAt())
                .questions(questions)
                .build();
    }

    private static int roadmapVersion(StudentOnboarding onboarding) {
        return onboarding.getRoadmapGenerationVersion() == null ? 0 : onboarding.getRoadmapGenerationVersion();
    }
}
