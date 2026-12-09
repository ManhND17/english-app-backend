package com.example.english_app.entity.practice;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.ContentScope;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** A grammar topic (e.g. present perfect) that grammar exercises are written for. */
@Entity
@Table(name = "grammar_points")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class GrammarPoint {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Short id;

    /** Stable code, e.g. {@code PRESENT_PERFECT}. */
    @Column(nullable = false, unique = true, length = 50)
    private String code;

    @Column(name = "name_vi", nullable = false, length = 150)
    private String nameVi;

    @Column(name = "name_en", nullable = false, length = 150)
    private String nameEn;

    @Enumerated(EnumType.STRING)
    @Column(name = "cefr_level", nullable = false, length = 2)
    private CefrLevel cefrLevel;

    /** Short reminder of the rule, shown before an exercise. */
    @Column(name = "summary_vi", columnDefinition = "TEXT")
    private String summaryVi;

    @Column(name = "sort_order", nullable = false)
    @Builder.Default
    private Short sortOrder = 0;

    @Column(name = "is_active", nullable = false)
    @Builder.Default
    private Boolean isActive = true;

    @Column(name = "reference_source", length = 30)
    private String referenceSource;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "reference_items", columnDefinition = "jsonb")
    private String referenceItems;

    @Column(name = "reference_note", length = 500)
    private String referenceNote;

    @Enumerated(EnumType.STRING)
    @Column(name = "content_scope", nullable = false, length = 20)
    @Builder.Default
    private ContentScope contentScope = ContentScope.SYSTEM;
}
