package com.example.english_app.service.user;

import java.time.LocalDateTime;

/** Published inside the request transaction and consumed only after a successful commit. */
public record AccountDeletionWakeupEvent(LocalDateTime availableAt) {
}
