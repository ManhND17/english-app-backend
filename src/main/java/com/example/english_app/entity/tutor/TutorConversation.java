package com.example.english_app.entity.tutor;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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

@Entity
@Table(name = "ai_conversation")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TutorConversation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "document_id")
    private Long documentId;

    /** Title of the course material the conversation was opened on; kept after the material is deleted. */
    @Column(name = "document_title", length = 300)
    private String documentTitle;

    @Column(length = 120)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String summary;

    @Column(name = "summarized_until_id")
    private Long summarizedUntilId;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    /** Set by the service on every new message, so the list is ordered by last activity. */
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;
}
