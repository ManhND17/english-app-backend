package com.example.english_app.dto.request;

import java.util.List;

import com.example.english_app.entity.enums.CefrLevel;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** What the learner has typed so far; every field is optional, but there must be something to work from. */
@Data
public class ScenarioSuggestRequest {
    @Size(max = 300, message = "Mô tả tối đa 300 ký tự")
    private String description;

    @Size(max = 100)
    private String title;

    @Size(max = 500)
    private String situation;

    @Size(max = 80)
    private String aiRole;

    @Size(max = 300)
    private String aiBehavior;

    @Size(max = 3)
    private List<@Size(max = 150) String> goals;

    private CefrLevel cefrLevel;

    @Size(max = 5)
    private List<@Size(max = 120) String> hints;

    @AssertTrue(message = "Hãy nhập mô tả hoặc tình huống")
    public boolean isDescribed() {
        return description != null && !description.isBlank() || situation != null && !situation.isBlank();
    }
}
