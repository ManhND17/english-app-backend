package com.example.english_app.config;

import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.jsontype.BasicPolymorphicTypeValidator;
import com.fasterxml.jackson.databind.jsontype.PolymorphicTypeValidator;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.data.redis.serializer.GenericJackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import org.springframework.data.redis.serializer.StringRedisSerializer;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

@Slf4j
@Configuration
public class RedisConfig implements CachingConfigurer {

    private GenericJackson2JsonRedisSerializer createJsonRedisSerializer() {
        ObjectMapper objectMapper = new ObjectMapper();
        objectMapper.registerModule(new JavaTimeModule());
        objectMapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

        PolymorphicTypeValidator ptv = BasicPolymorphicTypeValidator.builder()
                .allowIfBaseType(Object.class)
                .build();
        objectMapper.activateDefaultTyping(ptv, ObjectMapper.DefaultTyping.EVERYTHING, JsonTypeInfo.As.PROPERTY);

        return new GenericJackson2JsonRedisSerializer(objectMapper);
    }

    @Bean
    public RedisMessageListenerContainer redisMessageListenerContainer(RedisConnectionFactory connectionFactory) {
        RedisMessageListenerContainer container = new RedisMessageListenerContainer();
        container.setConnectionFactory(connectionFactory);
        return container;
    }

    @Bean
    public RedisTemplate<String, Object> redisTemplate(RedisConnectionFactory connectionFactory) {
        RedisTemplate<String, Object> template = new RedisTemplate<>();
        template.setConnectionFactory(connectionFactory);

        GenericJackson2JsonRedisSerializer jsonSerializer = createJsonRedisSerializer();
        StringRedisSerializer stringSerializer = new StringRedisSerializer();

        // Use StringRedisSerializer for keys
        template.setKeySerializer(stringSerializer);
        template.setHashKeySerializer(stringSerializer);

        // Use GenericJackson2JsonRedisSerializer for values
        template.setValueSerializer(jsonSerializer);
        template.setHashValueSerializer(jsonSerializer);

        template.afterPropertiesSet();
        return template;
    }

    @Bean
    public CacheManager cacheManager(RedisConnectionFactory connectionFactory) {
        GenericJackson2JsonRedisSerializer jsonSerializer = createJsonRedisSerializer();
        StringRedisSerializer stringSerializer = new StringRedisSerializer();

        RedisCacheConfiguration defaultConfig = RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(Duration.ofMinutes(10))
                .disableCachingNullValues()
                .computePrefixWith(cacheName -> "english_app:v1:" + cacheName + "::")
                .serializeKeysWith(RedisSerializationContext.SerializationPair.fromSerializer(stringSerializer))
                .serializeValuesWith(RedisSerializationContext.SerializationPair.fromSerializer(jsonSerializer));

        Map<String, RedisCacheConfiguration> cacheConfigs = new HashMap<>();

        // Teacher dashboard caches (Tiered TTL)
        cacheConfigs.put("teacher_dashboard_course_summaries", defaultConfig.entryTtl(Duration.ofMinutes(5)));
        cacheConfigs.put("teacher_dashboard_activity", defaultConfig.entryTtl(Duration.ofMinutes(5)));
        cacheConfigs.put("teacher_dashboard_skill", defaultConfig.entryTtl(Duration.ofMinutes(10)));
        cacheConfigs.put("teacher_dashboard_score", defaultConfig.entryTtl(Duration.ofMinutes(10)));
        cacheConfigs.put("teacher_dashboard_at_risk", defaultConfig.entryTtl(Duration.ofMinutes(5)));
        cacheConfigs.put("teacher_dashboard_recent", defaultConfig.entryTtl(Duration.ofMinutes(2)));
        cacheConfigs.put("teacher_dashboard_assessments", defaultConfig.entryTtl(Duration.ofMinutes(5)));
        cacheConfigs.put("teacher_dashboard_mistakes", defaultConfig.entryTtl(Duration.ofMinutes(15)));

        // Admin dashboard caches
        cacheConfigs.put("admin_subscription_summary", defaultConfig.entryTtl(Duration.ofMinutes(5)));
        cacheConfigs.put("admin_question_stats", defaultConfig.entryTtl(Duration.ofMinutes(15)));

        // IPA caches
        cacheConfigs.put("ipa_phonemes_v2", defaultConfig.entryTtl(Duration.ofHours(24)));
        cacheConfigs.put("ipa_phoneme_detail_v2", defaultConfig.entryTtl(Duration.ofHours(24)));

        return RedisCacheManager.builder(connectionFactory)
                .cacheDefaults(defaultConfig)
                .withInitialCacheConfigurations(cacheConfigs)
                .build();
    }

    /**
     * Production Fault-Tolerance: If Redis is temporarily down, times out, or fails to deserialize,
     * Spring Cache logs a warning and falls back gracefully to querying the database directly.
     * The API will never return HTTP 500 to the client because of Redis errors.
     */
    @Override
    public CacheErrorHandler errorHandler() {
        return new CacheErrorHandler() {
            @Override
            public void handleCacheGetError(RuntimeException exception, Cache cache, Object key) {
                log.warn("Redis GET failed on cache [{}], key [{}]: {}. Fallback to DB.",
                        cache != null ? cache.getName() : "unknown", key, exception.getMessage());
            }

            @Override
            public void handleCachePutError(RuntimeException exception, Cache cache, Object key, Object value) {
                log.warn("Redis PUT failed on cache [{}], key [{}]: {}. Continuing without cache.",
                        cache != null ? cache.getName() : "unknown", key, exception.getMessage());
            }

            @Override
            public void handleCacheEvictError(RuntimeException exception, Cache cache, Object key) {
                log.warn("Redis EVICT failed on cache [{}], key [{}]: {}. Continuing.",
                        cache != null ? cache.getName() : "unknown", key, exception.getMessage());
            }

            @Override
            public void handleCacheClearError(RuntimeException exception, Cache cache) {
                log.warn("Redis CLEAR failed on cache [{}]: {}. Continuing.",
                        cache != null ? cache.getName() : "unknown", exception.getMessage());
            }
        };
    }
}
