package com.example.english_app.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.domain.Page;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PageResponse<T> {
    private int currentPage;
    private int pageSize;
    private int totalPages;
    private long totalElements;
    private List<T> content;

    /** {@code currentPage} counts from 0, like the {@code page} request parameter: the page sent is the page returned. */
    public static <T> PageResponse<T> of(Page<T> page) {
        return of(page, page.getContent());
    }

    /** The page's numbers with content mapped separately (e.g. in one batch for the whole page). */
    public static <T> PageResponse<T> of(Page<?> page, List<T> content) {
        return PageResponse.<T>builder()
                .currentPage(page.getNumber())
                .pageSize(page.getSize())
                .totalPages(page.getTotalPages())
                .totalElements(page.getTotalElements())
                .content(content)
                .build();
    }
}
