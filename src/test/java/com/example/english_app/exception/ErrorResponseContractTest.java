package com.example.english_app.exception;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The error body the mobile app parses: numeric code, message, HTTP status, path (the docs quote these codes). */
class ErrorResponseContractTest {

    @RestController
    static class Failing {
        @GetMapping("/forbidden")
        public String forbidden() {
            throw ErrorCode.STUDENT_NOT_IN_COURSE.toException();
        }

        @GetMapping("/full")
        public String full() {
            throw ErrorCode.COURSE_FULL.toException();
        }
    }

    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new Failing())
            .setControllerAdvice(new GlobalExceptionHandler()).build();

    @Test
    void forbiddenAndConflictErrorsCarryStatusCodeMessageAndPath() throws Exception {
        mvc.perform(get("/forbidden").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.code").value(9007))
                .andExpect(jsonPath("$.message").value("Học viên không thuộc khóa học này"))
                .andExpect(jsonPath("$.path").value("/forbidden"))
                .andExpect(jsonPath("$.timestamp").exists());

        mvc.perform(get("/full").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.code").value(9409))
                .andExpect(jsonPath("$.error").value("Conflict"));
    }
}
