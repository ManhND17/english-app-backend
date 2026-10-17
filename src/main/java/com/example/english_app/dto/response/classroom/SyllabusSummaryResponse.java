package com.example.english_app.dto.response.classroom;

import lombok.Builder;
import lombok.Data;

/** Counters of the whole course syllabus, whatever the list's search and week filter. */
@Data
@Builder
public class SyllabusSummaryResponse {
    private long lessons;
    /** Highest week number; null while the syllabus is empty. */
    private Short lastWeek;
}
