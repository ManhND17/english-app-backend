package com.example.english_app.realtime;

public interface RealtimePublisher {
    void sendToUser(Long userId, String type, Object data);
}

