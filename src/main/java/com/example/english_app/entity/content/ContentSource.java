package com.example.english_app.entity.content;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "content_sources")
@Getter
@Setter
@NoArgsConstructor
public class ContentSource {

    @Id
    @Column(length = 30)
    private String code;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(length = 500)
    private String url;

    @Column(nullable = false, length = 200)
    private String license;

    @Column(name = "attribution_text", nullable = false, columnDefinition = "TEXT")
    private String attributionText;

    @Column(name = "applies_to", length = 300)
    private String appliesTo;

    @Column(name = "sort_order", nullable = false)
    private Short sortOrder;

    @Column(name = "is_active", nullable = false)
    private Boolean isActive;
}
