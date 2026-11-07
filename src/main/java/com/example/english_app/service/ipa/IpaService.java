package com.example.english_app.service.ipa;

import com.example.english_app.dto.response.PageResponse;
import com.example.english_app.dto.response.ipa.IpaBookmarkResponse;
import com.example.english_app.dto.response.ipa.IpaMasterySummaryResponse;
import com.example.english_app.dto.response.ipa.IpaMinimalPairResponse;
import com.example.english_app.dto.response.ipa.IpaPhonemeBookmarkResponse;
import com.example.english_app.dto.response.ipa.IpaPhonemeDetailResponse;
import com.example.english_app.dto.response.ipa.IpaPhonemeResponse;
import com.example.english_app.dto.response.ipa.IpaPracticeHistoryDetailResponse;
import com.example.english_app.dto.response.ipa.IpaPracticeHistoryResponse;
import com.example.english_app.dto.response.ipa.PronunciationRuleDetailResponse;
import com.example.english_app.dto.response.ipa.PronunciationRuleResponse;
import com.example.english_app.entity.enums.PhonemeType;
import com.example.english_app.entity.enums.PronunciationRuleCategory;

import java.util.List;

public interface IpaService {
    List<IpaPhonemeResponse> getAllPhonemes(PhonemeType type, Boolean isCommonError);
    IpaPhonemeDetailResponse getPhonemeDetail(Short id);
    IpaPhonemeDetailResponse getPhonemeDetail(Long userId, Short id);
    IpaBookmarkResponse toggleBookmark(Long userId, Short phonemeId);
    IpaMasterySummaryResponse getPhonemeMastery(Long userId);
    PageResponse<IpaPracticeHistoryResponse> getPracticeHistory(
            Long userId, Short phonemeId, Long exampleWordId, int page, int size);
    IpaPracticeHistoryDetailResponse getPracticeHistoryDetail(Long userId, Long practiceId);
    List<IpaMinimalPairResponse> getMinimalPairs();
    List<PronunciationRuleResponse> getPronunciationRules(PronunciationRuleCategory category);
    PronunciationRuleDetailResponse getPronunciationRuleDetail(Long id);
    List<IpaPhonemeBookmarkResponse> getBookmarkedPhonemes(Long userId);
}
