package com.example.english_app.entity.enums;

/** How a skill's mastery is estimated (adaptive v2 §3). */
public enum MasteryModel {
    /** Exponential moving average of scores (v1). */
    EWMA,
    /** Elo rating of the learner against question difficulty. */
    ELO,
    /** Average FSRS recall of the learned words. */
    FSRS,
    /** One-dimensional Kalman filter over scored attempts. */
    KALMAN
}
