package com.example.english_app.service.ipa;

import com.example.english_app.dto.response.PageResponse;
import com.example.english_app.dto.response.ipa.IpaBookmarkResponse;
import com.example.english_app.dto.response.ipa.IpaPhonemeDetailResponse;
import com.example.english_app.dto.response.ipa.IpaPhonemeResponse;
import com.example.english_app.dto.response.ipa.IpaPracticeHistoryDetailResponse;
import com.example.english_app.dto.response.ipa.IpaPracticeHistoryResponse;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.PhonemeType;
import com.example.english_app.entity.ipa.IpaExampleWord;
import com.example.english_app.entity.ipa.IpaPhoneme;
import com.example.english_app.entity.ipa.PronunciationPracticeLog;
import com.example.english_app.entity.ipa.StudentPhonemeBookmarkId;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.ipa.IpaMinimalPairRepository;
import com.example.english_app.repository.ipa.IpaPhonemeRepository;
import com.example.english_app.repository.ipa.IpaPronunciationRuleRepository;
import com.example.english_app.repository.ipa.PronunciationPracticeLogRepository;
import com.example.english_app.repository.ipa.StudentPhonemeBookmarkRepository;
import com.example.english_app.repository.user.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import com.example.english_app.repository.classroom.AssignmentRepository;
import com.example.english_app.repository.ipa.IpaExampleWordRepository;
import com.example.english_app.service.classroom.CourseContentAccess;
import org.mockito.Mockito;
import org.springframework.cache.annotation.Cacheable;

@ExtendWith(MockitoExtension.class)
@DisplayName("IpaServiceImpl Unit Tests")
class IpaServiceImplTest {

    @Mock private IpaPhonemeRepository phonemeRepository;
    @Mock private StudentPhonemeBookmarkRepository bookmarkRepository;
    @Mock private UserRepository userRepository;
    @Mock private PronunciationPracticeLogRepository practiceLogRepository;
    @Mock private IpaMinimalPairRepository minimalPairRepository;
    @Mock private IpaPronunciationRuleRepository ruleRepository;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private IpaPhonemeDetailCache phonemeDetailCache;
    private IpaServiceImpl ipaService;

    private IpaPhoneme mockPhoneme;

    @BeforeEach
    void setUp() {
        phonemeDetailCache = new IpaPhonemeDetailCache(phonemeRepository);
        ipaService = new IpaServiceImpl(
                phonemeRepository,
                bookmarkRepository,
                userRepository,
                practiceLogRepository,
                minimalPairRepository,
                ruleRepository,
                objectMapper,
                phonemeDetailCache
        , new CourseContentAccess(Mockito.mock(AssignmentRepository.class), Mockito.mock(UserRepository.class)), Mockito.mock(IpaExampleWordRepository.class));
        mockPhoneme = IpaPhoneme.builder()
                .id((short) 1)
                .symbol("ʃ")
                .phonemeType(PhonemeType.CONSONANT)
                .nameVi("âm sh")
                .audioMaleUrl("https://cdn/male/sh.mp3")
                .audioFemaleUrl("https://cdn/female/sh.mp3")
                .cefrIntroLevel(CefrLevel.A1)
                .isCommonVnError(true)
                .exampleWords(List.of(
                        IpaExampleWord.builder().id(1L).word("she").build()
                ))
                .build();
    }

    @Test
    @DisplayName("getAllPhonemes: không filter → gọi findByFilters(null, null)")
    void getAllPhonemes_noFilter_callsFindByFilters() {
        given(phonemeRepository.findByFilters(null, null)).willReturn(List.of(mockPhoneme));

        List<IpaPhonemeResponse> result = ipaService.getAllPhonemes(null, null);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).symbol()).isEqualTo("ʃ");
        verify(phonemeRepository).findByFilters(null, null);
    }

    @Test
    @DisplayName("getAllPhonemes: filter type=CONSONANT → gọi findByFilters(CONSONANT, null)")
    void getAllPhonemes_withTypeFilter_callsFindByFiltersWithType() {
        given(phonemeRepository.findByFilters(PhonemeType.CONSONANT, null)).willReturn(List.of(mockPhoneme));

        List<IpaPhonemeResponse> result = ipaService.getAllPhonemes(PhonemeType.CONSONANT, null);

        assertThat(result).hasSize(1);
        verify(phonemeRepository).findByFilters(PhonemeType.CONSONANT, null);
    }

    @Test
    @DisplayName("getAllPhonemes: isCommonError=true → chỉ trả về âm lỗi phổ biến")
    void getAllPhonemes_withCommonErrorFilter_returnsOnlyErrors() {
        given(phonemeRepository.findByFilters(null, true)).willReturn(List.of(mockPhoneme));

        List<IpaPhonemeResponse> result = ipaService.getAllPhonemes(null, true);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).isCommonVnError()).isTrue();
    }

    @Test
    @DisplayName("getPhonemeDetail: phoneme tồn tại → trả về detail đầy đủ")
    void getPhonemeDetail_exists_returnsFullDetail() {
        given(phonemeRepository.findByIdWithWords((short) 1)).willReturn(Optional.of(mockPhoneme));

        IpaPhonemeDetailResponse detail = ipaService.getPhonemeDetail((short) 1);

        assertThat(detail.symbol()).isEqualTo("ʃ");
        assertThat(detail.exampleWords()).hasSize(1);
    }

    @Test
    @DisplayName("getPhonemeDetail: không tồn tại → throw PHONEME_NOT_FOUND (404)")
    void getPhonemeDetail_notFound_throwsAppException() {
        given(phonemeRepository.findByIdWithWords((short) 99)).willReturn(Optional.empty());

        assertThatThrownBy(() -> ipaService.getPhonemeDetail((short) 99))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> assertThat(((AppException) ex).getErrorCode())
                        .isEqualTo(ErrorCode.PHONEME_NOT_FOUND));
    }

    @Test
    @DisplayName("toggleBookmark: chưa có → thêm mới, isBookmarked=true")
    void toggleBookmark_notExists_addsAndReturnsTrue() {
        given(bookmarkRepository.existsById(any(StudentPhonemeBookmarkId.class))).willReturn(false);
        given(userRepository.getReferenceById(1L)).willReturn(null);
        given(phonemeRepository.getReferenceById((short) 1)).willReturn(mockPhoneme);

        IpaBookmarkResponse result = ipaService.toggleBookmark(1L, (short) 1);

        assertThat(result.isBookmarked()).isTrue();
        assertThat(result.getPhonemeId()).isEqualTo((short) 1);
        verify(bookmarkRepository, never()).deleteById(any());
    }

    @Test
    @DisplayName("toggleBookmark: đã có → xóa, isBookmarked=false")
    void toggleBookmark_exists_removesAndReturnsFalse() {
        given(bookmarkRepository.existsById(any(StudentPhonemeBookmarkId.class))).willReturn(true);

        IpaBookmarkResponse result = ipaService.toggleBookmark(1L, (short) 1);

        assertThat(result.isBookmarked()).isFalse();
        assertThat(result.getPhonemeId()).isEqualTo((short) 1);
        verify(bookmarkRepository).deleteById(any(StudentPhonemeBookmarkId.class));
    }

    @Test
    void getPhonemeDetail_withUserId_attachesBookmarkStatus() {
        given(phonemeRepository.findByIdWithWords((short) 1)).willReturn(Optional.of(mockPhoneme));
        given(bookmarkRepository.existsById(new StudentPhonemeBookmarkId(1L, (short) 1))).willReturn(true);

        IpaPhonemeDetailResponse detail = ipaService.getPhonemeDetail(1L, (short) 1);

        assertThat(detail.isBookmarked()).isTrue();
        assertThat(detail.symbol()).isEqualTo("ʃ");
    }

    @Test
    void phonemeDetailCacheHasCacheableAnnotation() throws NoSuchMethodException {
        var method = IpaPhonemeDetailCache.class.getMethod("getPhonemeDetail", Short.class);
        var cacheable = method.getAnnotation(Cacheable.class);
        assertThat(cacheable).isNotNull();
        assertThat(cacheable.value()).contains("ipa_phoneme_detail_v2");
    }

    @Test
    void getPracticeHistory_returnsPagedSummaryAndClampsMaxSize() {
        given(phonemeRepository.existsById((short) 10)).willReturn(true);
        PronunciationPracticeLog logEntry = PronunciationPracticeLog.builder()
                .id(52L)
                .overallScore((short) 75)
                .fluencyScore((short) 78)
                .completenessScore((short) 100)
                .stressCorrect(null)
                .practicedAt(LocalDateTime.of(2026, 11, 7, 11, 0))
                .build();
        IpaExampleWord word = IpaExampleWord.builder()
                .id(20L)
                .word("ball")
                .ipaTranscription("/bɔːl/")
                .meaningVi("quả bóng")
                .build();

        List<Object[]> rows = Collections.singletonList(new Object[]{logEntry, word});
        doReturn(new PageImpl<>(rows, PageRequest.of(0, 50), 1))
                .when(practiceLogRepository)
                .findHistoryPageByStudentAndPhoneme(eq(1L), eq((short) 10), eq(20L), eq(PageRequest.of(0, 50)));

        PageResponse<IpaPracticeHistoryResponse> page =
                ipaService.getPracticeHistory(1L, (short) 10, 20L, 0, 200);

        assertThat(page.getTotalElements()).isEqualTo(1);
        assertThat(page.getContent()).hasSize(1);
        IpaPracticeHistoryResponse item = page.getContent().get(0);
        assertThat(item.getId()).isEqualTo(52L);
        assertThat(item.getExampleWordId()).isEqualTo(20L);
        assertThat(item.getPhonemeId()).isEqualTo((short) 10);
        assertThat(item.getWord()).isEqualTo("ball");
        assertThat(item.getMeaningVi()).isEqualTo("quả bóng");
        assertThat(item.getScoreLevel()).isEqualTo("GOOD");
        assertThat(item.getScoreColor()).isEqualTo("YELLOW");
    }

    @Test
    void getPracticeHistoryDetail_parsesStructuredJsonWithPhonemesAndSyllables() {
        String detailJson = """
                {
                  "accuracyScore": 75,
                  "phonemes": [
                    {
                      "phoneme": "b",
                      "expectedPhoneme": "b",
                      "recognizedPhoneme": "b",
                      "accuracyScore": 92,
                      "errorType": "NONE",
                      "correctionHint": null,
                      "scoreLevel": "EXCELLENT",
                      "color": "GREEN"
                    },
                    {
                      "phoneme": "ɔ",
                      "expectedPhoneme": "ɔ",
                      "recognizedPhoneme": "ɑ",
                      "accuracyScore": 55,
                      "errorType": "SUBSTITUTION",
                      "correctionHint": "Nghe giống âm /ɑ/",
                      "scoreLevel": "NEEDS_PRACTICE",
                      "color": "RED"
                    }
                  ],
                  "syllables": [
                    {
                      "syllable": "bɔl",
                      "accuracyScore": 75,
                      "scoreLevel": "GOOD",
                      "color": "YELLOW"
                    }
                  ]
                }
                """;
        PronunciationPracticeLog logEntry = PronunciationPracticeLog.builder()
                .id(52L)
                .overallScore((short) 75)
                .fluencyScore((short) 78)
                .completenessScore((short) 100)
                .phonemeDetailJson(detailJson)
                .practicedAt(LocalDateTime.of(2026, 11, 7, 11, 5))
                .build();
        IpaPhoneme phoneme = IpaPhoneme.builder().id((short) 10).symbol("ɔː").build();
        IpaExampleWord word = IpaExampleWord.builder()
                .id(20L)
                .word("ball")
                .ipaTranscription("/bɔːl/")
                .meaningVi("quả bóng")
                .audioUrl("https://cdn.example.com/words/ball.mp3")
                .phoneme(phoneme)
                .build();

        doReturn(Collections.singletonList(new Object[]{logEntry, word, phoneme}))
                .when(practiceLogRepository)
                .findDetailByIdAndStudentId(52L, 1L);

        IpaPracticeHistoryDetailResponse detail = ipaService.getPracticeHistoryDetail(1L, 52L);

        assertThat(detail.getPracticeId()).isEqualTo(52L);
        assertThat(detail.getPhonemeSymbol()).isEqualTo("ɔː");
        assertThat(detail.getWordAudioUrl()).isNull();
        assertThat(detail.getTtsUrl()).contains("text=ball");
        assertThat(detail.getPhonemes()).hasSize(2);
        assertThat(detail.getPhonemes().get(1).recognizedPhoneme()).isEqualTo("ɑ");
        assertThat(detail.getSyllables()).hasSize(1);
        assertThat(detail.getSyllables().get(0).syllable()).isEqualTo("bɔl");
    }

    @Test
    void getPracticeHistoryDetail_supportsLegacyArrayJsonAndRejectsMissingLog() {
        String legacyArrayJson = "[{\"phoneme\":\"ʃ\",\"accuracyScore\":88,\"color\":\"GREEN\"}]";
        PronunciationPracticeLog logEntry = PronunciationPracticeLog.builder()
                .id(12L)
                .overallScore((short) 88)
                .phonemeDetailJson(legacyArrayJson)
                .practicedAt(LocalDateTime.of(2026, 10, 1, 9, 0))
                .build();
        IpaExampleWord word = IpaExampleWord.builder()
                .id(1L)
                .word("she")
                .ipaTranscription("/ʃiː/")
                .audioUrl("https://blob.real-cdn.net/words/she.mp3")
                .phoneme(mockPhoneme)
                .build();

        doReturn(Collections.singletonList(new Object[]{logEntry, word, mockPhoneme}))
                .when(practiceLogRepository)
                .findDetailByIdAndStudentId(12L, 1L);

        IpaPracticeHistoryDetailResponse legacyDetail = ipaService.getPracticeHistoryDetail(1L, 12L);
        assertThat(legacyDetail.getPhonemes()).hasSize(1);
        assertThat(legacyDetail.getPhonemes().get(0).scoreLevel()).isEqualTo("EXCELLENT");
        assertThat(legacyDetail.getSyllables()).isEmpty();
        assertThat(legacyDetail.getWordAudioUrl()).isEqualTo("https://blob.real-cdn.net/words/she.mp3");

        doReturn(Collections.emptyList()).when(practiceLogRepository).findDetailByIdAndStudentId(999L, 1L);
        assertThatThrownBy(() -> ipaService.getPracticeHistoryDetail(1L, 999L))
                .isInstanceOfSatisfying(AppException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.PRACTICE_LOG_NOT_FOUND));
    }
}
