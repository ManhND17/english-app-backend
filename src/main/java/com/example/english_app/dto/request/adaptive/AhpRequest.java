package com.example.english_app.dto.request.adaptive;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * One 4 x 4 pairwise comparison matrix per teacher, rows and columns in the order NEED (filling the learner's gap),
 * GOAL, ROADMAP, DEADLINE, on Saaty's 1–9 scale: a[i][j] = how much more important criterion i is than j.
 */
public record AhpRequest(@NotEmpty @Size(max = 50) List<List<List<Double>>> matrices) {
}
