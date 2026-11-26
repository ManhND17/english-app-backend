package com.example.english_app.controller.tutor;

import com.example.english_app.config.TutorProperties;
import com.example.english_app.config.TutorWebConfig;
import com.example.english_app.dto.response.tutor.TutorConfigResponse;
import com.example.english_app.dto.response.tutor.TutorMessageResponse;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.enums.TutorFileType;
import com.example.english_app.entity.enums.TutorMessageStatus;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.exception.GlobalExceptionHandler;
import com.example.english_app.service.tutor.TutorAccess;
import com.example.english_app.service.tutor.TutorChatService;
import com.example.english_app.service.tutor.TutorDocumentService;
import com.example.english_app.service.tutor.TutorGuard;
import com.example.english_app.service.tutor.TutorUser;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.handler.MappedInterceptor;
import org.springframework.web.util.ServletRequestPathUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** GET /tutor/config and GET /tutor/messages/{id}: what the app reads to set itself up and to settle an answer. */
class TutorStateContractTest {

    private static final TutorUser STUDENT = new TutorUser(5, Role.STUDENT);

    private final TutorChatService chat = mock(TutorChatService.class);
    private final TutorAccess access = mock(TutorAccess.class);
    private final TutorGuard guard = mock(TutorGuard.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        when(access.current()).thenReturn(STUDENT);
        mvc = MockMvcBuilders
                .standaloneSetup(new TutorController(chat, mock(TutorDocumentService.class), access, guard))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void onlyConfigStaysReachableWhileTheTutorIsOff() {
        MappedInterceptor disabledCheck = tutorInterceptor();

        assertThat(disabledCheck.matches(request("/api/v1/tutor/config"))).isFalse();
        assertThat(disabledCheck.matches(request("/api/v1/tutor/messages/9"))).isTrue();
        assertThat(disabledCheck.matches(request("/api/v1/admin/tutor/usage"))).isTrue();
    }

    @Test
    void configTellsTheLimitsAndWhetherTheTutorIsOn() throws Exception {
        when(guard.config(STUDENT)).thenReturn(new TutorConfigResponse(false, 1000, null,
                new TutorConfigResponse.Attachment(List.of(TutorFileType.PDF), 10_485_760, 3, 7)));

        mvc.perform(get("/api/v1/tutor/config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enabled").value(false))
                .andExpect(jsonPath("$.data.maxMessageChars").value(1000))
                .andExpect(jsonPath("$.data.attachment.fileTypes[0]").value("PDF"))
                .andExpect(jsonPath("$.data.attachment.maxPerConversation").value(3));
    }

    @Test
    void oneMessageAlwaysHasArraysForItsItems() throws Exception {
        when(chat.message(STUDENT, 9)).thenReturn(TutorMessageResponse.builder().id(9L).conversationId(4L)
                .content("").citations(List.of()).actions(List.of()).status(TutorMessageStatus.FAILED).build());

        mvc.perform(get("/api/v1/tutor/messages/9"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("FAILED"))
                .andExpect(jsonPath("$.data.citations").isArray())
                .andExpect(jsonPath("$.data.actions").isArray());
    }

    @Test
    void someoneElsesMessageIsNotFound() throws Exception {
        when(chat.message(STUDENT, 9)).thenThrow(ErrorCode.TUTOR_MESSAGE_NOT_FOUND.toException());

        mvc.perform(get("/api/v1/tutor/messages/9"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(9511));
    }

    private static MappedInterceptor tutorInterceptor() {
        Registry registry = new Registry();
        new TutorWebConfig(new TutorProperties()).addInterceptors(registry);
        return (MappedInterceptor) registry.interceptors().getFirst();
    }

    private static MockHttpServletRequest request(String uri) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", uri);
        request.setRequestURI(uri);
        ServletRequestPathUtils.parseAndCache(request);
        return request;
    }

    private static final class Registry extends InterceptorRegistry {
        List<Object> interceptors() {
            return getInterceptors();
        }
    }
}
