package com.example.english_app.service.demo;

import com.example.english_app.entity.enums.CefrLevel;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** A seeded student as the course seeder sees it; {@code lastActiveDay} is null for one who never studied. */
record DemoStudent(long id, LocalDateTime joinedAt, CefrLevel level, LocalDate lastActiveDay) {
}
