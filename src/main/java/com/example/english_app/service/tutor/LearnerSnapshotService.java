package com.example.english_app.service.tutor;

import com.example.english_app.config.TutorProperties;
import com.example.english_app.service.tutor.port.LearnerDataPort;
import com.example.english_app.service.tutor.port.LearnerDataPort.LearnerSnapshot;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

/** The student's own learning data for the prompt, cached briefly since a conversation asks several questions. */
@Slf4j
@Service
@RequiredArgsConstructor
public class LearnerSnapshotService {

    private final LearnerDataPort learnerData;
    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;
    private final TutorProperties properties;

    /** Called after the student learns something, so the next question sees it instead of the 5-minute cache. */
    public void evict(long studentId) {
        try {
            redis.delete(key(studentId));
        } catch (RuntimeException e) {
            log.warn("Cannot evict cached learner snapshot: studentId={}", studentId, e);
        }
    }

    private static String key(long studentId) {
        return "tutor:snapshot:" + studentId;
    }

    public LearnerSnapshot forStudent(long studentId) {
        String key = key(studentId);
        try {
            String cached = redis.opsForValue().get(key);
            if (cached != null) {
                return objectMapper.readValue(cached, LearnerSnapshot.class);
            }
        } catch (Exception e) {
            log.warn("Cannot read cached learner snapshot: studentId={}", studentId, e);
        }
        LearnerSnapshot snapshot = learnerData.snapshot(studentId);
        try {
            redis.opsForValue().set(key, objectMapper.writeValueAsString(snapshot), properties.getLearnerSnapshotTtl());
        } catch (Exception e) {
            log.warn("Cannot cache learner snapshot: studentId={}", studentId, e);
        }
        return snapshot;
    }
}
