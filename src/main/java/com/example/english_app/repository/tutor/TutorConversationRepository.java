package com.example.english_app.repository.tutor;

import com.example.english_app.entity.tutor.TutorConversation;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TutorConversationRepository extends JpaRepository<TutorConversation, Long> {

    Optional<TutorConversation> findByIdAndUserId(Long id, Long userId);

    Page<TutorConversation> findByUserIdOrderByUpdatedAtDescIdDesc(Long userId, Pageable pageable);

    @Modifying
    @Query("UPDATE TutorConversation c SET c.updatedAt = :at WHERE c.id = :id")
    void touch(@Param("id") Long id, @Param("at") LocalDateTime at);

    @Modifying
    @Query("UPDATE TutorConversation c SET c.summary = :summary, c.summarizedUntilId = :untilId WHERE c.id = :id")
    void saveSummary(@Param("id") Long id, @Param("summary") String summary, @Param("untilId") Long untilId);
}
