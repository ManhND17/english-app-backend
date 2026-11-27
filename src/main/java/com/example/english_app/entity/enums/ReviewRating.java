package com.example.english_app.entity.enums;

/**
 * Mức độ nhớ một từ: học viên tự đánh giá sau Flashcard, hoặc server suy ra khi chấm phiên ôn và lượt minigame.
 * WordMemory quy đổi sang 4 mức của FSRS: AGAIN 1, HARD 2, FAIR và GOOD cùng là 3, EASY 4.
 */
public enum ReviewRating {
    /** Hoàn toàn không nhớ. */
    AGAIN,
    /** Sai, nhưng nhìn đáp án thì có vẻ quen. */
    HARD,
    /** Đúng nhưng mất thời gian đáng kể để nhớ ra. */
    FAIR,
    /** Đúng sau một chút do dự. */
    GOOD,
    /** Đúng ngay lập tức, không cần suy nghĩ. */
    EASY
}

