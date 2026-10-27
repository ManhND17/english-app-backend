package com.example.english_app.service.practice;

import com.example.english_app.dto.request.practice.SkillExerciseGenerateRequest;
import com.example.english_app.dto.request.practice.SkillExerciseUpsertRequest;
import com.example.english_app.dto.response.practice.AdminSkillExerciseResponse;
import com.example.english_app.dto.response.practice.AiSkillExerciseResponse;
import com.example.english_app.dto.response.practice.ExerciseContentIssueResponse;
import com.example.english_app.dto.response.practice.ExerciseContentValidationResponse;
import com.example.english_app.dto.response.practice.SkillExerciseGenerationResponse;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.ExerciseItemType;
import com.example.english_app.entity.enums.ExerciseOrigin;
import com.example.english_app.entity.enums.ExerciseStatus;
import com.example.english_app.entity.enums.PracticeSkill;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.practice.GrammarPoint;
import com.example.english_app.entity.practice.SkillExercise;
import com.example.english_app.entity.practice.SkillExerciseItem;
import com.example.english_app.entity.user.User;
import com.example.english_app.entity.vocabulary.Topic;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.practice.GrammarPointRepository;
import com.example.english_app.repository.practice.SkillExerciseItemRepository;
import com.example.english_app.repository.practice.SkillExerciseRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.repository.vocabulary.TopicRepository;
import com.example.english_app.service.audio.AzureTtsService;
import com.example.english_app.service.integration.AiTextService;
import com.example.english_app.service.integration.CloudinaryService;
import com.example.english_app.service.notification.NotificationOutboxService;
import com.example.english_app.service.storage.StoredFileStore;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SkillExerciseGenerationServiceTest {

    @Mock
    private AiTextService aiTextService;
    @Mock
    private SkillExercisePromptFactory promptFactory;
    @Mock
    private ExerciseContentValidator contentValidator;
    @Mock
    private SkillExerciseAdminService adminService;
    @Mock
    private SkillExerciseEditorAccess editorAccess;
    @Mock
    private TopicRepository topicRepository;
    @Mock
    private GrammarPointRepository grammarPointRepository;
    @Mock
    private ListeningAudioService listeningAudioService;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private SkillExerciseGenerationService service;
    private Topic topic;
    private User admin;

    @BeforeEach
    void setUp() {
        service = new SkillExerciseGenerationService(
                aiTextService,
                promptFactory,
                contentValidator,
                adminService,
                editorAccess,
                topicRepository,
                grammarPointRepository,
                listeningAudioService,
                3);
        topic = Topic.builder()
                .id((short) 2)
                .nameEn("Daily life")
                .nameVi("Đời sống")
                .isActive(true)
                .build();
        admin = User.builder()
                .id(7L)
                .email("admin@example.com")
                .fullName("Admin")
                .role(Role.ADMIN)
                .build();
        lenient().when(editorAccess.currentUser()).thenReturn(admin);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        service.close();
    }

    @Test
    void validFirstAttemptIsPersistedAsGeneratedDraft() {
        SkillExerciseGenerateRequest request = readingRequest(CefrLevel.A1);
        when(topicRepository.findByIdAndIsActiveTrue((short) 2)).thenReturn(Optional.of(topic));
        when(promptFactory.initial(request, topic, null, 1)).thenReturn("initial");
        when(aiTextService.generateSkillExercise("initial")).thenReturn(aiReading());
        when(contentValidator.validate(any(), any(), any())).thenReturn(valid());
        when(adminService.createGeneratedDraft(any(), eq(admin))).thenReturn(adminResponse(10L));

        SkillExerciseGenerationResponse response = service.generate(request);

        assertThat(response.requestedCount()).isEqualTo(1);
        assertThat(response.generatedCount()).isEqualTo(1);
        assertThat(response.failedCount()).isZero();
        ArgumentCaptor<SkillExerciseUpsertRequest> candidate =
                ArgumentCaptor.forClass(SkillExerciseUpsertRequest.class);
        verify(adminService).createGeneratedDraft(candidate.capture(), eq(admin));
        assertThat(candidate.getValue().topicId()).isEqualTo((short) 2);
        assertThat(candidate.getValue().audioUrl()).isNull();
        assertThat(candidate.getValue().items()).hasSize(5);
        verify(aiTextService).generateSkillExercise("initial");
    }

    @Test
    void deserializingJsonNullOptionsAndAcceptedAnswersNormalizesToJavaNull() throws Exception {
        String rawJson = """
                {
                  "title": "Present Simple Practice",
                  "passage": null,
                  "transcript": null,
                  "estimatedMinutes": 5,
                  "items": [
                    {
                      "position": 1,
                      "itemType": "MULTIPLE_CHOICE",
                      "prompt": {"question": "My brother _____ to school every morning."},
                      "options": [{"key": "A", "text": "go"}, {"key": "B", "text": "goes"}, {"key": "C", "text": "going"}, {"key": "D", "text": "went"}],
                      "expectedAnswer": "B",
                      "acceptedAnswers": null,
                      "explanationVi": "Giải thích"
                    },
                    {
                      "position": 2,
                      "itemType": "FILL_BLANK",
                      "prompt": {"sentence": "She ___ to work."},
                      "options": null,
                      "expectedAnswer": "walks",
                      "acceptedAnswers": null,
                      "explanationVi": "Giải thích"
                    }
                  ]
                }
                """;
        AiSkillExerciseResponse parsed = objectMapper.readValue(rawJson, AiSkillExerciseResponse.class);

        assertThat(parsed.items().get(0).acceptedAnswers()).isNull();
        assertThat(parsed.items().get(1).options()).isNull();
        assertThat(parsed.items().get(1).acceptedAnswers()).isNull();
    }

    @Test
    void invalidFirstAttemptIsCorrectedExactlyOnceThenPersisted() {
        SkillExerciseGenerateRequest request = readingRequest(CefrLevel.A1);
        ExerciseContentValidationResponse invalid = invalid("ITEM_COUNT", "items");
        when(topicRepository.findByIdAndIsActiveTrue((short) 2)).thenReturn(Optional.of(topic));
        when(promptFactory.initial(request, topic, null, 1)).thenReturn("initial");
        when(promptFactory.correction("initial", invalid.errors())).thenReturn("correction");
        when(aiTextService.generateSkillExercise("initial")).thenReturn(aiReading());
        when(aiTextService.generateSkillExercise("correction")).thenReturn(aiReading());
        when(contentValidator.validate(any(), any(), any())).thenReturn(invalid, valid());
        when(adminService.createGeneratedDraft(any(), eq(admin))).thenReturn(adminResponse(11L));

        SkillExerciseGenerationResponse response = service.generate(request);

        assertThat(response.generatedCount()).isEqualTo(1);
        assertThat(response.failed()).isEmpty();
        verify(aiTextService).generateSkillExercise("initial");
        verify(aiTextService).generateSkillExercise("correction");
        verify(adminService).createGeneratedDraft(any(), eq(admin));
    }

    @Test
    void invalidTwiceIsReportedAndNeverStored() {
        SkillExerciseGenerateRequest request = readingRequest(CefrLevel.A1);
        ExerciseContentValidationResponse invalid = invalid("MCQ_OPTIONS", "items.options");
        when(topicRepository.findByIdAndIsActiveTrue((short) 2)).thenReturn(Optional.of(topic));
        when(promptFactory.initial(request, topic, null, 1)).thenReturn("initial");
        when(promptFactory.correction("initial", invalid.errors())).thenReturn("correction");
        when(aiTextService.generateSkillExercise(any())).thenReturn(aiReading());
        when(contentValidator.validate(any(), any(), any())).thenReturn(invalid);

        SkillExerciseGenerationResponse response = service.generate(request);

        assertThat(response.generatedCount()).isZero();
        assertThat(response.failedCount()).isEqualTo(1);
        assertThat(response.failed().getFirst().reasonCode()).isEqualTo("AI_CONTENT_INVALID");
        assertThat(response.failed().getFirst().validationErrors())
                .extracting(ExerciseContentIssueResponse::code)
                .containsExactly("MCQ_OPTIONS");
        verify(aiTextService, times(2)).generateSkillExercise(any());
        verify(adminService, never()).createGeneratedDraft(any(), any());
    }

    @Test
    void providerFailureIsRetriedOnce() {
        SkillExerciseGenerateRequest request = readingRequest(CefrLevel.A1);
        when(topicRepository.findByIdAndIsActiveTrue((short) 2)).thenReturn(Optional.of(topic));
        when(promptFactory.initial(request, topic, null, 1)).thenReturn("initial");
        when(promptFactory.correction("initial", List.of())).thenReturn("correction");
        when(aiTextService.generateSkillExercise("initial"))
                .thenThrow(ErrorCode.SKILL_EXERCISE_GENERATION_FAILED.toException());
        when(aiTextService.generateSkillExercise("correction")).thenReturn(aiReading());
        when(contentValidator.validate(any(), any(), any())).thenReturn(valid());
        when(adminService.createGeneratedDraft(any(), eq(admin))).thenReturn(adminResponse(12L));

        SkillExerciseGenerationResponse response = service.generate(request);

        assertThat(response.generatedCount()).isEqualTo(1);
        verify(aiTextService, times(2)).generateSkillExercise(any());
    }

    @Test
    void batchReturnsPartialSuccessWithoutStoringRejectedVariant() {
        SkillExerciseGenerateRequest request = new SkillExerciseGenerateRequest(
                PracticeSkill.READING, CefrLevel.A1, (short) 2, null, 2);
        AiSkillExerciseResponse validAi = withTitle(aiReading(), "Valid variant");
        AiSkillExerciseResponse invalidAi = withTitle(aiReading(), "Invalid variant");
        ExerciseContentValidationResponse invalid = invalid("ITEM_COUNT", "items");
        when(topicRepository.findByIdAndIsActiveTrue((short) 2)).thenReturn(Optional.of(topic));
        when(promptFactory.initial(request, topic, null, 1)).thenReturn("variant-1");
        when(promptFactory.initial(request, topic, null, 2)).thenReturn("variant-2");
        when(promptFactory.correction("variant-2", invalid.errors())).thenReturn("variant-2-correction");
        when(aiTextService.generateSkillExercise("variant-1")).thenReturn(validAi);
        when(aiTextService.generateSkillExercise("variant-2")).thenReturn(invalidAi);
        when(aiTextService.generateSkillExercise("variant-2-correction")).thenReturn(invalidAi);
        when(contentValidator.validate(any(), any(), any())).thenAnswer(invocation -> {
            SkillExercise exercise = invocation.getArgument(0);
            return "Valid variant".equals(exercise.getTitle()) ? valid() : invalid;
        });
        when(adminService.createGeneratedDraft(any(), eq(admin))).thenReturn(adminResponse(14L));

        SkillExerciseGenerationResponse response = service.generate(request);

        assertThat(response.requestedCount()).isEqualTo(2);
        assertThat(response.generatedCount()).isEqualTo(1);
        assertThat(response.failedCount()).isEqualTo(1);
        assertThat(response.failed().getFirst().variant()).isEqualTo(2);
        verify(adminService, times(1)).createGeneratedDraft(any(), eq(admin));
    }

    @Test
    void listeningDraftGetsAudioAfterPersistence() {
        SkillExerciseGenerateRequest request = new SkillExerciseGenerateRequest(
                PracticeSkill.LISTENING, CefrLevel.A1, (short) 2, null, 1);
        AdminSkillExerciseResponse draft = adminListeningResponse(30L, null, null);
        AdminSkillExerciseResponse withAudio = adminListeningResponse(
                30L, "https://cdn/listening.mp3", (short) 45);
        when(topicRepository.findByIdAndIsActiveTrue((short) 2)).thenReturn(Optional.of(topic));
        when(promptFactory.initial(request, topic, null, 1)).thenReturn("listening");
        when(aiTextService.generateSkillExercise("listening")).thenReturn(aiListening());
        when(contentValidator.validate(any(), any(), any())).thenReturn(valid());
        when(adminService.createGeneratedDraft(any(), eq(admin))).thenReturn(draft);
        when(listeningAudioService.generate(30L, admin)).thenReturn(withAudio);

        SkillExerciseGenerationResponse response = service.generate(request);

        assertThat(response.generated()).singleElement()
                .extracting(AdminSkillExerciseResponse::audioUrl)
                .isEqualTo("https://cdn/listening.mp3");
        assertThat(response.warnings()).isEmpty();
        verify(listeningAudioService).generate(30L, admin);
    }

    @Test
    void listeningAudioFailureKeepsDraftAndReturnsActionableWarning() {
        SkillExerciseGenerateRequest request = new SkillExerciseGenerateRequest(
                PracticeSkill.LISTENING, CefrLevel.A1, (short) 2, null, 1);
        when(topicRepository.findByIdAndIsActiveTrue((short) 2)).thenReturn(Optional.of(topic));
        when(promptFactory.initial(request, topic, null, 1)).thenReturn("listening");
        when(aiTextService.generateSkillExercise("listening")).thenReturn(aiListening());
        when(contentValidator.validate(any(), any(), any())).thenReturn(valid());
        when(adminService.createGeneratedDraft(any(), eq(admin))).thenReturn(adminListeningResponse(31L, null, null));
        when(listeningAudioService.generate(31L, admin))
                .thenThrow(ErrorCode.LISTENING_AUDIO_FAILED.toException());

        SkillExerciseGenerationResponse response = service.generate(request);

        assertThat(response.generatedCount()).isEqualTo(1);
        assertThat(response.failedCount()).isZero();
        assertThat(response.generated().getFirst().id()).isEqualTo(31L);
        assertThat(response.warnings()).singleElement().satisfies(warning -> {
            assertThat(warning.exerciseId()).isEqualTo(31L);
            assertThat(warning.code()).isEqualTo("LISTENING_AUDIO_FAILED");
        });
    }

    @Test
    void listeningGenerationAcrossVirtualThreadAttachesAudioWithoutSecurityContextLeak() {
        User teacher = User.builder()
                .id(42L)
                .email("teacher@example.com")
                .fullName("Teacher")
                .role(Role.TEACHER)
                .build();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        teacher.getEmail(),
                        "n/a",
                        List.of(new SimpleGrantedAuthority("ROLE_TEACHER"))));

        UserRepository userRepository = mock(UserRepository.class);
        SkillExerciseRepository exerciseRepository = mock(SkillExerciseRepository.class);
        SkillExerciseItemRepository itemRepository = mock(SkillExerciseItemRepository.class);
        StoredFileStore storedFileStore = mock(StoredFileStore.class);
        NotificationOutboxService notificationOutboxService = mock(NotificationOutboxService.class);
        ListeningSsmlBuilder ssmlBuilder = mock(ListeningSsmlBuilder.class);
        AzureTtsService azureTtsService = mock(AzureTtsService.class);
        CloudinaryService cloudinaryService = mock(CloudinaryService.class);

        when(userRepository.findByEmail(teacher.getEmail())).thenReturn(Optional.of(teacher));
        when(topicRepository.findByIdAndIsActiveTrue((short) 2)).thenReturn(Optional.of(topic));
        when(contentValidator.validate(any(), anyList(), any())).thenReturn(valid());

        AtomicReference<SkillExercise> storedExercise = new AtomicReference<>();
        List<SkillExerciseItem> storedItems = new ArrayList<>();
        when(exerciseRepository.saveAndFlush(any())).thenAnswer(invocation -> {
            SkillExercise incoming = invocation.getArgument(0);
            if (incoming.getId() == null) {
                incoming.setId(88L);
                incoming.setLockVersion(0L);
            }
            storedExercise.set(incoming);
            return incoming;
        });
        when(itemRepository.saveAllAndFlush(anyList())).thenAnswer(invocation -> {
            List<SkillExerciseItem> items = invocation.getArgument(0);
            storedItems.clear();
            storedItems.addAll(items);
            return items;
        });
        when(exerciseRepository.findDetailedById(88L)).thenAnswer(invocation -> Optional.ofNullable(storedExercise.get()));
        when(exerciseRepository.findByIdForUpdate(88L)).thenAnswer(invocation -> Optional.ofNullable(storedExercise.get()));
        when(itemRepository.findAllByExerciseIdOrderByPositionAsc(88L)).thenAnswer(invocation -> List.copyOf(storedItems));

        byte[] mp3 = new byte[600];
        mp3[0] = 'I';
        mp3[1] = 'D';
        mp3[2] = '3';
        when(ssmlBuilder.build(any())).thenReturn("<speak>dialog</speak>");
        when(azureTtsService.synthesizeSsml("<speak>dialog</speak>")).thenAnswer(invocation -> {
            assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
            return mp3;
        });
        when(cloudinaryService.uploadWithMetadataStaged(mp3, "video", "skill-exercises/listening"))
                .thenReturn(new CloudinaryService.UploadedFile(
                        "https://cdn/generated-listening.mp3",
                        "skill-exercises/listening_88",
                        "video",
                        45.0,
                        101L));

        SkillExerciseEditorAccess realEditorAccess = new SkillExerciseEditorAccess(userRepository);
        SkillExerciseAdminService realAdminService = new SkillExerciseAdminService(
                exerciseRepository,
                itemRepository,
                grammarPointRepository,
                topicRepository,
                realEditorAccess,
                contentValidator,
                storedFileStore,
                notificationOutboxService);
        SkillExerciseAudioStore realAudioStore = new SkillExerciseAudioStore(
                exerciseRepository,
                itemRepository,
                contentValidator,
                storedFileStore,
                realEditorAccess);
        ListeningAudioService realListeningAudioService = new ListeningAudioService(
                realAudioStore,
                ssmlBuilder,
                azureTtsService,
                cloudinaryService,
                storedFileStore,
                realAdminService);

        SkillExerciseGenerationService integratedService = new SkillExerciseGenerationService(
                aiTextService,
                promptFactory,
                contentValidator,
                realAdminService,
                realEditorAccess,
                topicRepository,
                grammarPointRepository,
                realListeningAudioService,
                3);
        try {
            SkillExerciseGenerateRequest request = new SkillExerciseGenerateRequest(
                    PracticeSkill.LISTENING, CefrLevel.A1, (short) 2, null, 1);
            when(promptFactory.initial(request, topic, null, 1)).thenReturn("listening-prompt");
            when(aiTextService.generateSkillExercise("listening-prompt")).thenReturn(aiListening());

            SkillExerciseGenerationResponse response = integratedService.generate(request);

            assertThat(response.generatedCount()).isEqualTo(1);
            assertThat(response.warnings()).isEmpty();
            assertThat(response.generated()).singleElement().satisfies(generated -> {
                assertThat(generated.id()).isEqualTo(88L);
                assertThat(generated.audioUrl()).isEqualTo("https://cdn/generated-listening.mp3");
                assertThat(generated.audioDurationSeconds()).isEqualTo((short) 45);
                assertThat(generated.createdBy().id()).isEqualTo(42L);
            });
            verify(storedFileStore).activate(101L);
        } finally {
            integratedService.close();
        }
    }

    @Test
    void unauthenticatedCallerIsRejectedBeforeCallingGemini() {
        SkillExerciseGenerateRequest request = readingRequest(CefrLevel.A1);
        when(topicRepository.findByIdAndIsActiveTrue((short) 2)).thenReturn(Optional.of(topic));
        when(editorAccess.currentUser()).thenThrow(ErrorCode.UNAUTHORIZED.toException());

        assertThatThrownBy(() -> service.generate(request))
                .isInstanceOfSatisfying(AppException.class,
                        exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.UNAUTHORIZED));

        verify(aiTextService, never()).generateSkillExercise(any());
    }

    @Test
    void grammarUsesCanonicalCatalogSummaryInsteadOfAiRuleText() {
        GrammarPoint grammarPoint = GrammarPoint.builder()
                .id((short) 5)
                .code("PRESENT_SIMPLE")
                .nameEn("Present simple")
                .nameVi("Hiện tại đơn")
                .cefrLevel(CefrLevel.A1)
                .summaryVi("Quy tắc đã được Admin kiểm duyệt.")
                .isActive(true)
                .build();
        SkillExerciseGenerateRequest request = new SkillExerciseGenerateRequest(
                PracticeSkill.GRAMMAR, CefrLevel.A1, null, (short) 5, 1);
        AiSkillExerciseResponse ai = new AiSkillExerciseResponse(
                "Present simple", "Quy tắc AI có thể sai", null, (short) 6, aiReading().items());
        when(grammarPointRepository.findByIdAndIsActiveTrue((short) 5)).thenReturn(Optional.of(grammarPoint));
        when(promptFactory.initial(request, null, grammarPoint, 1)).thenReturn("initial");
        when(aiTextService.generateSkillExercise("initial")).thenReturn(ai);
        when(contentValidator.validate(any(), any(), any())).thenReturn(valid());
        when(adminService.createGeneratedDraft(any(), eq(admin))).thenReturn(adminResponse(13L));

        service.generate(request);

        ArgumentCaptor<SkillExerciseUpsertRequest> candidate =
                ArgumentCaptor.forClass(SkillExerciseUpsertRequest.class);
        verify(adminService).createGeneratedDraft(candidate.capture(), eq(admin));
        assertThat(candidate.getValue().passage()).isEqualTo("Quy tắc đã được Admin kiểm duyệt.");
        assertThat(candidate.getValue().topicId()).isNull();
        assertThat(candidate.getValue().grammarPointId()).isEqualTo((short) 5);
    }

    @Test
    void unsupportedCefrIsRejectedBeforeCallingGemini() {
        SkillExerciseGenerateRequest request = readingRequest(CefrLevel.C2);

        assertThatThrownBy(() -> service.generate(request))
                .isInstanceOfSatisfying(AppException.class,
                        exception -> assertThat(exception.getErrorCode())
                                .isEqualTo(ErrorCode.EXERCISE_INVALID_CONTENT));

        verify(topicRepository, never()).findByIdAndIsActiveTrue(any());
        verify(aiTextService, never()).generateSkillExercise(any());
    }

    private SkillExerciseGenerateRequest readingRequest(CefrLevel cefr) {
        return new SkillExerciseGenerateRequest(
                PracticeSkill.READING, cefr, (short) 2, null, 1);
    }

    private AiSkillExerciseResponse aiReading() {
        List<AiSkillExerciseResponse.Item> items = java.util.stream.IntStream.rangeClosed(1, 5)
                .mapToObj(position -> new AiSkillExerciseResponse.Item(
                        (short) position,
                        ExerciseItemType.MULTIPLE_CHOICE,
                        objectMapper.createObjectNode().put("question", "Question " + position + "?"),
                        objectMapper.createArrayNode()
                                .add(option("A", "One"))
                                .add(option("B", "Two"))
                                .add(option("C", "Three"))
                                .add(option("D", "Four")),
                        "A",
                        null,
                        "Giải thích đáp án."))
                .toList();
        return new AiSkillExerciseResponse(
                "A day at school", "word ".repeat(80), null, (short) 6, items);
    }

    private AiSkillExerciseResponse aiListening() {
        AiSkillExerciseResponse reading = aiReading();
        return new AiSkillExerciseResponse(
                "At the station",
                null,
                "word ".repeat(80),
                (short) 6,
                reading.items());
    }

    private AiSkillExerciseResponse withTitle(AiSkillExerciseResponse source, String title) {
        return new AiSkillExerciseResponse(
                title,
                source.passage(),
                source.transcript(),
                source.estimatedMinutes(),
                source.items());
    }

    private com.fasterxml.jackson.databind.node.ObjectNode option(String key, String text) {
        return objectMapper.createObjectNode().put("key", key).put("text", text);
    }

    private ExerciseContentValidationResponse valid() {
        return new ExerciseContentValidationResponse(true, List.of(), List.of());
    }

    private ExerciseContentValidationResponse invalid(String code, String field) {
        return new ExerciseContentValidationResponse(
                false,
                List.of(new ExerciseContentIssueResponse(code, field, null, "Dữ liệu không hợp lệ")),
                List.of());
    }

    private AdminSkillExerciseResponse adminResponse(Long id) {
        return new AdminSkillExerciseResponse(
                id,
                PracticeSkill.READING,
                CefrLevel.A1,
                (short) 2,
                "Đời sống",
                null,
                null,
                null,
                "A day at school",
                "word ".repeat(80),
                null,
                null,
                null,
                (short) 6,
                ExerciseStatus.DRAFT,
                (short) 1,
                null,
                ExerciseOrigin.AI,
                null,
                null,
                null,
                null,
                null,
                0L,
                List.of(),
                valid());
    }

    private AdminSkillExerciseResponse adminListeningResponse(
            Long id,
            String audioUrl,
            Short audioDurationSeconds) {
        return new AdminSkillExerciseResponse(
                id,
                PracticeSkill.LISTENING,
                CefrLevel.A1,
                (short) 2,
                "Đời sống",
                null,
                null,
                null,
                "At the station",
                null,
                "word ".repeat(80),
                audioUrl,
                audioDurationSeconds,
                (short) 6,
                ExerciseStatus.DRAFT,
                (short) 1,
                null,
                ExerciseOrigin.AI,
                null,
                null,
                null,
                null,
                null,
                0L,
                List.of(),
                valid());
    }
}
