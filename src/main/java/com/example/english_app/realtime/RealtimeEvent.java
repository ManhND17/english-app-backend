package com.example.english_app.realtime;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class RealtimeEvent {

    @Builder.Default
    private String eventId = UUID.randomUUID().toString();

    private String type;

    @Builder.Default
    private Instant sentAt = Instant.now();

    /** Used internally for Redis routing; excluded from client payload if null */
    private Long targetUserId;

    private Object data;

    public static RealtimeEvent of(String type, Long targetUserId, Object data) {
        return RealtimeEvent.builder()
                .eventId(UUID.randomUUID().toString())
                .type(type)
                .sentAt(Instant.now())
                .targetUserId(targetUserId)
                .data(data)
                .build();
    }
}

