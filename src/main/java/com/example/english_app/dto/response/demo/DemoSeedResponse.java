package com.example.english_app.dto.response.demo;

import java.util.List;

public record DemoSeedResponse(
        List<Account> personas,
        List<Account> teachers,
        int learners,
        int activeLearners,
        int courses,
        int enrollments,
        int subscriptions,
        int storeOrders,
        int removedAccounts,
        int leagueDaysReplayed,
        long durationMs) {

    public record Account(String email, String fullName, int activeDays) {
    }
}
