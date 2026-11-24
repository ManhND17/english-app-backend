package com.example.english_app.entity.enums;

/** Bucket size of a statistics time series; the value is PostgreSQL's date_trunc unit. */
public enum StatsGranularity {
    DAY("day"),
    WEEK("week"),
    MONTH("month");

    private final String sqlUnit;

    StatsGranularity(String sqlUnit) {
        this.sqlUnit = sqlUnit;
    }

    public String sqlUnit() {
        return sqlUnit;
    }
}
