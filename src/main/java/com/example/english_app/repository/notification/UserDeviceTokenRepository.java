package com.example.english_app.repository.notification;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.stereotype.Repository;

import com.example.english_app.entity.notification.UserDeviceToken;

@Repository
public interface UserDeviceTokenRepository extends JpaRepository<UserDeviceToken, Long> {
    List<UserDeviceToken> findByUserId(Long userId);
    Optional<UserDeviceToken> findByUserIdAndToken(Long userId, String token);
    void deleteAllByUserId(Long userId);

    /** A device token belongs to the account signed in on that device now, never to an earlier one. */
    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM UserDeviceToken t WHERE t.token = :token AND t.user.id <> :userId")
    int deleteByTokenOfOtherUsers(@Param("token") String token, @Param("userId") Long userId);
}
