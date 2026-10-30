package com.example.english_app.dto.response.assessment;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FinalTestEligibilityResponse {

    private boolean eligible;
    private String reason;
    private Integer roadmapVersion;
    private Long activeSessionId;
    private Long latestReportId;
}

