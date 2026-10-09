package com.example.english_app.dto.response.adaptive;

import lombok.Builder;
import lombok.Value;

import java.util.List;

@Value
@Builder
public class StudyTimeResponse {
    String timezone;
    StudyDayResponse today;
    /** Oldest day first; days without study are present with zeros so charts need no gap handling. */
    List<StudyDayResponse> days;
}
