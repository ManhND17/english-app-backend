package com.example.english_app.dto.request.course;

import lombok.*;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AssignmentSubmissionRequest {
    /** The submitted result for PRONUNCIATION and SPEAKING; not used for VOCABULARY (submitted as a word list). */
    private Long resultRefId;
}
