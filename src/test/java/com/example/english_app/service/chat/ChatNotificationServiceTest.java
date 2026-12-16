package com.example.english_app.service.chat;

import com.example.english_app.entity.notification.UserDeviceToken;
import com.example.english_app.repository.notification.UserDeviceTokenRepository;
import com.example.english_app.service.notification.FcmService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class ChatNotificationServiceTest {
    @Test
    void offlineChatSkipsOnlyIosDevices() {
        FcmService fcm = mock(FcmService.class);
        UserDeviceTokenRepository devices = mock(UserDeviceTokenRepository.class);
        when(devices.findByUserId(1L)).thenReturn(List.of(
                UserDeviceToken.builder().deviceType("IOS").token("apple").build(),
                UserDeviceToken.builder().deviceType("ANDROID").token("android").build()));
        when(fcm.sendToken(eq("android"), any(), any(), eq(5L), eq("CHAT_MESSAGE"), any())).thenReturn(true);
        new ChatNotificationService(fcm, devices, new ObjectMapper())
                .sendOfflinePush(1L, "teacher", "hello", null, null, 5L);
        verify(fcm).sendToken(eq("android"), any(), any(), eq(5L), eq("CHAT_MESSAGE"), any());
        verifyNoMoreInteractions(fcm);
    }
}
