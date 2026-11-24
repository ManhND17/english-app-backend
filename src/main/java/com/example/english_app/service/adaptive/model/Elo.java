package com.example.english_app.service.adaptive.model;

/**
 * Elo rating of a learner against a question (Elo, 1978; Pelánek, 2016). The expected score is the Rasch model on
 * a 400/ln 10 scale: P = 1 / (1 + 10^((d − θ) / 400)).
 */
public final class Elo {

    private Elo() {
    }

    public static double expected(double ability, double difficulty) {
        return 1 / (1 + Math.pow(10, (difficulty - ability) / 400));
    }

    /** K(n) = alpha / (1 + beta × n): large while little is known, smaller as answers accumulate. */
    public static double k(double alpha, double beta, int answers) {
        return alpha / (1 + beta * Math.max(0, answers));
    }

    /** New ability and difficulty after one answer. */
    public static Result update(double ability, int abilityAnswers, double difficulty, int difficultyAnswers,
                                boolean correct, double studentAlpha, double studentBeta,
                                double itemAlpha, double itemBeta) {
        double expected = expected(ability, difficulty);
        double outcome = correct ? 1 : 0;
        double newAbility = ability + k(studentAlpha, studentBeta, abilityAnswers) * (outcome - expected);
        double newDifficulty = difficulty - k(itemAlpha, itemBeta, difficultyAnswers) * (outcome - expected);
        return new Result(newAbility, newDifficulty, expected);
    }

    public record Result(double ability, double difficulty, double expected) {
    }
}
