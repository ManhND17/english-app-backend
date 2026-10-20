package com.example.english_app.service.practice;

import com.example.english_app.dto.request.practice.SkillExerciseGenerateRequest;
import com.example.english_app.dto.request.practice.SkillExerciseItemRequest;
import com.example.english_app.dto.request.practice.SkillExerciseUpsertRequest;
import com.example.english_app.dto.response.practice.AdminSkillExerciseResponse;
import com.example.english_app.dto.response.practice.AiSkillExerciseResponse;
import com.example.english_app.dto.response.practice.ExerciseContentIssueResponse;
import com.example.english_app.dto.response.practice.ExerciseContentValidationResponse;
import com.example.english_app.dto.response.practice.SkillExerciseGenerationFailureResponse;
import com.example.english_app.dto.response.practice.SkillExerciseGenerationResponse;
import com.example.english_app.dto.response.practice.SkillExerciseGenerationWarningResponse;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.ExerciseStatus;
import com.example.english_app.entity.enums.PracticeSkill;
import com.example.english_app.entity.practice.GrammarPoint;
import com.example.english_app.entity.practice.SkillExercise;
import com.example.english_app.entity.practice.SkillExerciseItem;
import com.example.english_app.entity.vocabulary.Topic;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.practice.GrammarPointRepository;
import com.example.english_app.repository.vocabulary.TopicRepository;
import com.example.english_app.service.integration.AiTextService;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;

@Service
public class SkillExerciseGenerationService {

    private final AiTextService aiTextService;
    private final SkillExercisePromptFactory promptFactory;
    private final ExerciseContentValidator contentValidator;
    private final SkillExerciseAdminService adminService;
    private final TopicRepository topicRepository;
    private final GrammarPointRepository grammarPointRepository;
    private final ListeningAudioService listeningAudioService;
    private final int maxCount;
    /** Gemini is blocking network I/O; virtual threads keep servlet and common-pool threads free. */
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    public SkillExerciseGenerationService(
            AiTextService aiTextService,
            SkillExercisePromptFactory promptFactory,
            ExerciseContentValidator contentValidator,
            SkillExerciseAdminService adminService,
            TopicRepository topicRepository,
            GrammarPointRepository grammarPointRepository,
            ListeningAudioService listeningAudioService,
            @Value("${practice.ai-generate-max-count:3}") int maxCount) {
        this.aiTextService = aiTextService;
        this.promptFactory = promptFactory;
        this.contentValidator = contentValidator;
        this.adminService = adminService;
        this.topicRepository = topicRepository;
        this.grammarPointRepository = grammarPointRepository;
        this.listeningAudioService = listeningAudioService;
        this.maxCount = Math.max(1, Math.min(3, maxCount));
    }

    /**
     * Provider work runs concurrently, but persistence stays on the authenticated request thread so the
     * Spring SecurityContext used for createdBy audit is never lost.
     */
    public SkillExerciseGenerationResponse generate(SkillExerciseGenerateRequest request) {
        GenerationTarget target = requireValidTarget(request);

        List<CompletableFuture<GenerationOutcome>> futures = IntStream.rangeClosed(1, request.count())
                .mapToObj(variant -> CompletableFuture.supplyAsync(
                        () -> generateCandidate(request, target, variant), executor))
                .toList();
        CompletableFuture.allOf(futures.toArray(CompletableFuture[]::new)).join();

        List<PersistedDraft> persisted = new ArrayList<>();
        List<SkillExerciseGenerationFailureResponse> failed = new ArrayList<>();
        for (CompletableFuture<GenerationOutcome> future : futures) {
            GenerationOutcome outcome = future.join();
            if (outcome.request() != null) {
                persisted.add(new PersistedDraft(
                        outcome.variant(), adminService.createGeneratedDraft(outcome.request())));
            } else {
                failed.add(outcome.failure());
            }
        }

        List<CompletableFuture<AudioOutcome>> audioFutures = persisted.stream()
                .filter(draft -> draft.response().skill() == PracticeSkill.LISTENING)
                .map(draft -> CompletableFuture.supplyAsync(() -> generateAudio(draft), executor))
                .toList();
        CompletableFuture.allOf(audioFutures.toArray(CompletableFuture[]::new)).join();

        java.util.Map<Long, AudioOutcome> audioByExercise = audioFutures.stream()
                .map(CompletableFuture::join)
                .collect(java.util.stream.Collectors.toMap(
                        outcome -> outcome.response().id(), outcome -> outcome));
        List<AdminSkillExerciseResponse> generated = new ArrayList<>();
        List<SkillExerciseGenerationWarningResponse> warnings = new ArrayList<>();
        for (PersistedDraft draft : persisted) {
            AudioOutcome audio = audioByExercise.get(draft.response().id());
            generated.add(audio == null ? draft.response() : audio.response());
            if (audio != null && audio.warning() != null) {
                warnings.add(audio.warning());
            }
        }
        return new SkillExerciseGenerationResponse(
                request.count(), generated.size(), failed.size(), generated, failed, warnings);
    }

    private GenerationOutcome generateCandidate(
            SkillExerciseGenerateRequest request,
            GenerationTarget target,
            int variant) {
        String initialPrompt = promptFactory.initial(request, target.topic(), target.grammarPoint(), variant);
        Attempt first = attempt(initialPrompt, request, target);
        if (first.valid()) {
            return GenerationOutcome.success(variant, first.request());
        }

        String correctionPrompt = promptFactory.correction(initialPrompt, first.errors());
        Attempt corrected = attempt(correctionPrompt, request, target);
        if (corrected.valid()) {
            return GenerationOutcome.success(variant, corrected.request());
        }

        if (corrected.providerFailure()) {
            return GenerationOutcome.failure(new SkillExerciseGenerationFailureResponse(
                    variant,
                    "AI_PROVIDER_ERROR",
                    "Gemini không phản hồi hoặc không trả về JSON hợp lệ sau 2 lần thử",
                    List.of()));
        }
        return GenerationOutcome.failure(new SkillExerciseGenerationFailureResponse(
                variant,
                "AI_CONTENT_INVALID",
                "Nội dung AI không vượt qua kiểm tra chất lượng sau 2 lần thử",
                corrected.errors()));
    }

    private Attempt attempt(
            String prompt,
            SkillExerciseGenerateRequest request,
            GenerationTarget target) {
        try {
            AiSkillExerciseResponse ai = aiTextService.generateSkillExercise(prompt);
            SkillExerciseUpsertRequest candidate = toUpsertRequest(ai, request, target);
            ExerciseContentValidationResponse validation = validate(candidate, target);
            return validation.valid()
                    ? Attempt.success(candidate)
                    : Attempt.invalid(validation.errors());
        } catch (AppException exception) {
            // AiTextService logs provider/parser details without prompt or generated content.
            return Attempt.failedProvider();
        }
    }

    private AudioOutcome generateAudio(PersistedDraft draft) {
        try {
            return new AudioOutcome(listeningAudioService.generate(draft.response().id()), null);
        } catch (AppException exception) {
            return new AudioOutcome(draft.response(), new SkillExerciseGenerationWarningResponse(
                    draft.variant(),
                    draft.response().id(),
                    ErrorCode.LISTENING_AUDIO_FAILED.name(),
                    "Đã lưu bản nháp nhưng chưa sinh được audio; Admin có thể thử lại"));
        }
    }

    private SkillExerciseUpsertRequest toUpsertRequest(
            AiSkillExerciseResponse ai,
            SkillExerciseGenerateRequest request,
            GenerationTarget target) {
        List<SkillExerciseItemRequest> items = ai == null || ai.items() == null
                ? List.of()
                : ai.items().stream().map(item -> item == null ? null : new SkillExerciseItemRequest(
                        item.position(),
                        item.itemType(),
                        item.prompt(),
                        item.options(),
                        item.expectedAnswer(),
                        item.acceptedAnswers(),
                        item.explanationVi())).toList();

        String passage = switch (request.skill()) {
            case READING -> ai == null ? null : ai.passage();
            case LISTENING -> null;
            case GRAMMAR -> target.grammarPoint().getSummaryVi();
        };
        String transcript = request.skill() == PracticeSkill.LISTENING && ai != null
                ? ai.transcript()
                : null;

        return new SkillExerciseUpsertRequest(
                request.skill(),
                request.cefr(),
                target.topic() == null ? null : target.topic().getId(),
                target.grammarPoint() == null ? null : target.grammarPoint().getId(),
                ai == null ? null : ai.title(),
                passage,
                transcript,
                null,
                null,
                ai == null ? null : ai.estimatedMinutes(),
                null,
                items);
    }

    private ExerciseContentValidationResponse validate(
            SkillExerciseUpsertRequest request,
            GenerationTarget target) {
        SkillExercise exercise = SkillExercise.builder()
                .skill(request.skill())
                .cefrLevel(request.cefrLevel())
                .topic(target.topic())
                .grammarPoint(target.grammarPoint())
                .title(request.title())
                .passage(request.passage())
                .transcript(request.transcript())
                .audioUrl(null)
                .audioDurationSeconds(null)
                .estimatedMinutes(request.estimatedMinutes())
                .status(ExerciseStatus.DRAFT)
                .build();
        List<SkillExerciseItem> items = request.items() == null
                ? List.of()
                : request.items().stream().map(item -> item == null ? null : SkillExerciseItem.builder()
                        .exercise(exercise)
                        .position(item.position())
                        .itemType(item.itemType())
                        .prompt(item.prompt())
                        .options(item.options())
                        .expectedAnswer(item.expectedAnswer())
                        .acceptedAnswers(item.acceptedAnswers())
                        .explanationVi(item.explanationVi())
                        .build()).toList();
        return contentValidator.validate(exercise, items, ExerciseContentValidator.Phase.DRAFT);
    }

    private GenerationTarget requireValidTarget(SkillExerciseGenerateRequest request) {
        if (request == null) {
            throw invalid("REQUEST_REQUIRED", "request", "Yêu cầu sinh bài không được để trống");
        }
        if (request.skill() == null) {
            throw invalid("SKILL_REQUIRED", "skill", "Kỹ năng không được để trống");
        }
        if (request.cefr() == null || request.cefr() == CefrLevel.C2) {
            throw invalid("CEFR_UNSUPPORTED", "cefr", "Sinh bài chỉ hỗ trợ CEFR từ A1 đến C1");
        }
        if (request.count() == null || request.count() < 1 || request.count() > maxCount) {
            throw invalid("GENERATION_COUNT", "count",
                    "Mỗi lần chỉ được sinh từ 1 đến " + maxCount + " bài");
        }

        if (request.skill() == PracticeSkill.GRAMMAR) {
            if (request.grammarPointId() == null || request.topicId() != null) {
                throw invalid("INVALID_TARGET", "topicId/grammarPointId",
                        "Bài Ngữ pháp cần grammarPointId và không nhận topicId");
            }
            GrammarPoint grammarPoint = grammarPointRepository
                    .findByIdAndIsActiveTrue(request.grammarPointId())
                    .orElseThrow(() -> ErrorCode.GRAMMAR_POINT_NOT_FOUND.toException());
            if (grammarPoint.getCefrLevel() != request.cefr()) {
                throw invalid("GRAMMAR_CEFR_MISMATCH", "cefr",
                        "CEFR phải trùng với CEFR của chủ điểm ngữ pháp");
            }
            if (grammarPoint.getSummaryVi() == null || grammarPoint.getSummaryVi().isBlank()) {
                throw invalid("GRAMMAR_SUMMARY_REQUIRED", "grammarPointId",
                        "Chủ điểm ngữ pháp chưa có tóm tắt quy tắc để sinh bài an toàn");
            }
            return new GenerationTarget(null, grammarPoint);
        }

        if (request.topicId() == null || request.grammarPointId() != null) {
            throw invalid("INVALID_TARGET", "topicId/grammarPointId",
                    "Bài Đọc/Nghe cần topicId và không nhận grammarPointId");
        }
        Topic topic = topicRepository.findByIdAndIsActiveTrue(request.topicId())
                .orElseThrow(() -> ErrorCode.TOPIC_NOT_FOUND.toException());
        return new GenerationTarget(topic, null);
    }

    private RuntimeException invalid(String code, String field, String message) {
        ExerciseContentIssueResponse issue = new ExerciseContentIssueResponse(code, field, null, message);
        return ErrorCode.EXERCISE_INVALID_CONTENT.toException(
                new ExerciseContentValidationResponse(false, List.of(issue), List.of()));
    }

    @PreDestroy
    void close() {
        executor.shutdown();
    }

    private record GenerationTarget(Topic topic, GrammarPoint grammarPoint) {
    }

    private record GenerationOutcome(
            int variant,
            SkillExerciseUpsertRequest request,
            SkillExerciseGenerationFailureResponse failure) {

        private static GenerationOutcome success(int variant, SkillExerciseUpsertRequest request) {
            return new GenerationOutcome(variant, request, null);
        }

        private static GenerationOutcome failure(SkillExerciseGenerationFailureResponse failure) {
            return new GenerationOutcome(failure.variant(), null, failure);
        }
    }

    private record PersistedDraft(int variant, AdminSkillExerciseResponse response) {
    }

    private record AudioOutcome(
            AdminSkillExerciseResponse response,
            SkillExerciseGenerationWarningResponse warning) {
    }

    private record Attempt(
            SkillExerciseUpsertRequest request,
            List<ExerciseContentIssueResponse> errors,
            boolean providerFailure) {

        private static Attempt success(SkillExerciseUpsertRequest request) {
            return new Attempt(request, List.of(), false);
        }

        private static Attempt invalid(List<ExerciseContentIssueResponse> errors) {
            return new Attempt(null, List.copyOf(errors), false);
        }

        private static Attempt failedProvider() {
            return new Attempt(null, List.of(), true);
        }

        private boolean valid() {
            return request != null;
        }
    }
}
