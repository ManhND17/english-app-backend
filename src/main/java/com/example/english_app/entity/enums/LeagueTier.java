package com.example.english_app.entity.enums;

public enum LeagueTier {
    BRONZE(1),
    SILVER(2),
    GOLD(3),
    SAPPHIRE(4),
    DIAMOND(5);

    private final int level;

    LeagueTier(int level) {
        this.level = level;
    }

    public int level() {
        return level;
    }

    public boolean isBottom() {
        return this == BRONZE;
    }

    public boolean isTop() {
        return this == DIAMOND;
    }

    public LeagueTier up() {
        return isTop() ? this : of(level + 1);
    }

    public LeagueTier down() {
        return isBottom() ? this : of(level - 1);
    }

    public static LeagueTier of(int level) {
        for (LeagueTier tier : values()) {
            if (tier.level == level) return tier;
        }
        throw new IllegalArgumentException("Unknown league tier level " + level);
    }
}
