package com.example.english_app.service.demo;

import com.example.english_app.entity.enums.CefrLevel;

import java.util.List;

/**
 * One scripted learner. Days are counted back from today; {@code lastDaysAgo} 0 means still studying.
 * The final {@code streakDays} days before {@code lastDaysAgo} are always active, which is what the streak shows.
 */
record DemoPersona(
        String email,
        String fullName,
        int startDaysAgo,
        int lastDaysAgo,
        double activeChance,
        int streakDays,
        CefrLevel startLevel,
        CefrLevel finalTestLevel,
        int finalTestDay,
        int newWordsPerDay,
        int reviewCap,
        double pronunciationChance,
        double speakingChance,
        double exerciseChance) {

    static final List<DemoPersona> MAIN = List.of(
            new DemoPersona("minhanh.nguyen2004@gmail.com", "Nguyễn Minh Anh", 182, 0, 0.9, 120,
                    CefrLevel.A2, CefrLevel.B1, 110, 8, 30, 0.6, 0.2, 0.45),
            new DemoPersona("tranquocbao.97@gmail.com", "Trần Quốc Bảo", 90, 0, 0.4, 2,
                    CefrLevel.A2, null, 0, 12, 40, 0.3, 0.1, 0.25),
            new DemoPersona("lethuha.0312@gmail.com", "Lê Thu Hà", 14, 0, 0.85, 5,
                    CefrLevel.A1, null, 0, 6, 20, 0.5, 0.0, 0.35),
            new DemoPersona("phamduchuy.hn@gmail.com", "Phạm Đức Huy", 75, 21, 0.75, 9,
                    CefrLevel.B1, null, 0, 8, 25, 0.4, 0.15, 0.4));

    boolean hasFinalTest() {
        return finalTestLevel != null;
    }
}
