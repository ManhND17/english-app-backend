package com.example.english_app.entity.vocabulary;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.PartOfSpeech;
import com.example.english_app.entity.enums.VocabularyQualityFlag;
import com.example.english_app.entity.enums.VocabularySource;
import com.example.english_app.entity.enums.VocabularyStatus;
import com.example.english_app.entity.user.User;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

@Entity
@Table(name = "vocabulary")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Vocabulary {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "topic_id", nullable = false)
    private Topic topic;

    @Column(nullable = false, length = 150)
    private String word;

    @Column(name = "ipa_transcription", nullable = false, length = 300)
    private String ipaTranscription;

    @Enumerated(EnumType.STRING)
    @Column(name = "cefr_level", nullable = false)
    private CefrLevel cefrLevel;

    @Column(name = "definition_vi", nullable = false, columnDefinition = "TEXT")
    private String definitionVi;

    @Column(name = "image_url", length = 500)
    private String imageUrl;

    @Column(name = "audio_us_url", nullable = false, length = 500)
    private String audioUsUrl;

    @Column(name = "audio_uk_url", length = 500)
    private String audioUkUrl;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "collocation_json", columnDefinition = "jsonb")
    private String collocationJson;

    @Column(name = "nuance_note", columnDefinition = "TEXT")
    private String nuanceNote;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "example_sentences_json", columnDefinition = "jsonb", nullable = false)
    private String exampleSentencesJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "dialogue_json", columnDefinition = "jsonb")
    private String dialogueJson;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Builder.Default
    private VocabularyStatus status = VocabularyStatus.DRAFT;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by")
    private User createdBy;

    @Column(name = "published_at")
    private LocalDateTime publishedAt;

    /** Replace the list instead of mutating it: Hibernate compares converted values to detect a change. */
    @Convert(converter = PartOfSpeechConverter.class)
    @Column(name = "part_of_speech", length = 100)
    @Builder.Default
    private List<PartOfSpeech> partsOfSpeech = new ArrayList<>();

    /** Read-only view of the same column for JPQL, which cannot test a converted list. */
    @Column(name = "part_of_speech", insertable = false, updatable = false)
    private String partOfSpeechCodes;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private VocabularySource source = VocabularySource.MANUAL;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "attribution", columnDefinition = "jsonb")
    private String attributionJson;

    /** Replace the set instead of mutating it: Hibernate compares converted values to detect a change. */
    @Convert(converter = VocabularyQualityFlagsConverter.class)
    @Column(name = "quality_flags", length = 300)
    @Builder.Default
    private Set<VocabularyQualityFlag> qualityFlags = EnumSet.noneOf(VocabularyQualityFlag.class);

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "import_batch_id")
    private VocabularyImportBatch importBatch;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "updated_by")
    private User updatedBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reviewed_by")
    private User reviewedBy;

    @Column(name = "reviewed_at")
    private LocalDateTime reviewedAt;

    @Column(name = "review_note", length = 500)
    private String reviewNote;

    /** The person whose content a reviewer approves: the last editor, or the author when nobody edited it since. */
    public User lastEditor() {
        return updatedBy != null ? updatedBy : createdBy;
    }

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;
}
