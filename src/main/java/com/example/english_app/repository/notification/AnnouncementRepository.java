package com.example.english_app.repository.notification;

import com.example.english_app.entity.notification.Announcement;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AnnouncementRepository extends JpaRepository<Announcement, Long> {

    /** Newest first; {@code senderId} null = everyone's (admin), {@code kind} null = both kinds. */
    @EntityGraph(attributePaths = {"sender", "course", "assignment"})
    @Query("SELECT a FROM Announcement a WHERE (:senderId IS NULL OR a.sender.id = :senderId) "
            + "AND (:kind IS NULL OR a.kind = :kind) ORDER BY a.createdAt DESC, a.id DESC")
    Page<Announcement> search(@Param("senderId") Long senderId, @Param("kind") Announcement.Kind kind,
                              Pageable pageable);
}
