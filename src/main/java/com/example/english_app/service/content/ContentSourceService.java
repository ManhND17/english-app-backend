package com.example.english_app.service.content;

import com.example.english_app.dto.response.content.ContentSourceResponse;
import com.example.english_app.repository.content.ContentSourceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class ContentSourceService {

    private final ContentSourceRepository contentSourceRepository;

    @Transactional(readOnly = true)
    public List<ContentSourceResponse> activeSources() {
        return contentSourceRepository.findByIsActiveTrueOrderBySortOrderAscCodeAsc().stream()
                .map(source -> new ContentSourceResponse(source.getCode(), source.getName(), source.getUrl(),
                        source.getLicense(), source.getAttributionText(), source.getAppliesTo()))
                .toList();
    }
}
