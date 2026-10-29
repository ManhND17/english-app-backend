package com.example.english_app.service.ipa;

import com.example.english_app.dto.response.ipa.IpaExampleWordResponse;
import com.example.english_app.dto.response.ipa.IpaPhonemeDetailResponse;
import com.example.english_app.entity.ipa.IpaPhoneme;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.ipa.IpaPhonemeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class IpaPhonemeDetailCache {

    private final IpaPhonemeRepository ipaPhonemeRepository;

    @Cacheable(
            value = "ipa_phoneme_detail_v2",
            key = "#id",
            sync = true
    )
    @Transactional(readOnly = true)
    public IpaPhonemeDetailResponse getPhonemeDetail(Short id) {
        return ipaPhonemeRepository.findByIdWithWords(id)
                .map(this::mapToDetailResponse)
                .orElseThrow(() -> new AppException(ErrorCode.PHONEME_NOT_FOUND));
    }

    private IpaPhonemeDetailResponse mapToDetailResponse(IpaPhoneme p) {
        var words = p.getExampleWords().stream()
                .map(w -> IpaExampleWordResponse.of(w.getId(), w.getWord(), w.getIpaTranscription(),
                        w.getAudioUrl(), w.getMeaningVi(), w.getImageUrl()))
                .toList();
        return new IpaPhonemeDetailResponse(
                p.getId(), p.getSymbol(), p.getPhonemeType(), p.getNameVi(),
                p.getAudioMaleUrl(), p.getAudioFemaleUrl(), p.getVideoMouthUrl(),
                p.getIsCommonVnError(), p.getPronunciationTipVi(), p.getCefrIntroLevel(), words,
                null
        );
    }
}
