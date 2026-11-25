package com.example.english_app.entity.tutor;

import com.example.english_app.entity.enums.TutorDocumentKind;
import com.example.english_app.entity.enums.TutorDocumentStatus;
import com.example.english_app.entity.enums.TutorFileType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/** A course material or a chat attachment read into the tutor's knowledge base. */
@Entity
@Table(name = "kb_document")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TutorDocument {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private TutorDocumentKind kind;

    @Column(name = "material_id")
    private Long materialId;

    @Column(name = "course_id")
    private Long courseId;

    @Column(name = "conversation_id")
    private Long conversationId;

    @Column(name = "owner_id")
    private Long ownerId;

    @Column(nullable = false, length = 300)
    private String title;

    @Enumerated(EnumType.STRING)
    @Column(name = "file_type", nullable = false, length = 10)
    private TutorFileType fileType;

    @Column(name = "file_hash", length = 64)
    private String fileHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private TutorDocumentStatus status;

    @Column(length = 255)
    private String error;

    @Builder.Default
    @Column(nullable = false)
    private Integer attempts = 0;

    @Column(name = "page_count")
    private Integer pageCount;

    @Column(name = "char_count")
    private Integer charCount;

    @Builder.Default
    @Column(nullable = false)
    private Boolean truncated = false;

    @Column(name = "extracted_text", columnDefinition = "TEXT")
    private String extractedText;

    @Column(columnDefinition = "TEXT")
    private String summary;

    @Column(name = "summary_file_hash", length = 64)
    private String summaryFileHash;

    @Column(name = "expires_at")
    private LocalDateTime expiresAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;
}
