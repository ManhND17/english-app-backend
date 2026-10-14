package com.example.english_app.dto.request.billing;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Body Cloud Pub/Sub sends to a push endpoint; message.data is the base64 RTDN JSON. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record PubSubPushRequest(Message message, String subscription) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Message(String data, String messageId, String publishTime) {
    }
}
