package com.example.english_app.entity.enums;

/** Exercise types of a vocabulary review session (adaptive v2 §2.2). */
public enum VocabularyExerciseType {
    LISTEN_PICK_WORD(VocabularyExerciseGroup.RECOGNITION, true, false),
    LISTEN_PICK_MEANING(VocabularyExerciseGroup.RECOGNITION, true, false),
    IMAGE_PICK_WORD(VocabularyExerciseGroup.RECOGNITION, true, false),
    MATCH_PAIRS(VocabularyExerciseGroup.RECOGNITION, true, false),
    PICK_IPA(VocabularyExerciseGroup.RECOGNITION, true, false),
    SCRAMBLE(VocabularyExerciseGroup.RECALL, false, false),
    CLOZE_PICK(VocabularyExerciseGroup.RECALL, true, false),
    COLLOCATION_PICK(VocabularyExerciseGroup.RECALL, true, true),
    DIALOGUE_FILL(VocabularyExerciseGroup.RECALL, true, true),
    PICK_CORRECT_USAGE(VocabularyExerciseGroup.RECALL, true, true),
    TYPE_FROM_MEANING(VocabularyExerciseGroup.PRODUCTION, false, false),
    DICTATION(VocabularyExerciseGroup.PRODUCTION, false, false),
    CLOZE_TYPE(VocabularyExerciseGroup.PRODUCTION, false, true);

    private final VocabularyExerciseGroup group;
    private final boolean choice;
    private final boolean usage;

    VocabularyExerciseType(VocabularyExerciseGroup group, boolean choice, boolean usage) {
        this.group = group;
        this.choice = choice;
        this.usage = usage;
    }

    public VocabularyExerciseGroup group() {
        return group;
    }

    /** Answered by picking an option key (or pairs); otherwise typed. */
    public boolean choice() {
        return choice;
    }

    /** Checks how the word is used in context; counts towards PROFICIENT. */
    public boolean usage() {
        return usage;
    }

    /** A typed exercise of the production group: the evidence MASTERED needs. */
    public boolean typedProduction() {
        return group == VocabularyExerciseGroup.PRODUCTION;
    }
}
