package com.agent.memory;

import com.agent.core.AgentContext;
import com.agent.core.Memory;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Redis 会话存储
 * 用于分布式会话管理和持久化
 */
@Slf4j
public class RedisSessionStore implements Memory {

    private final RedisTemplate<String, String> redisTemplate;
    private final ObjectMapper objectMapper;
    private final String keyPrefix;
    private final Duration ttl;

    public RedisSessionStore(RedisTemplate<String, String> redisTemplate) {
        this(redisTemplate, "agent:session:", Duration.ofHours(24));
    }

    public RedisSessionStore(RedisTemplate<String, String> redisTemplate, 
                            String keyPrefix, 
                            Duration ttl) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = new ObjectMapper();
        this.objectMapper.findAndRegisterModules();
        this.keyPrefix = keyPrefix;
        this.ttl = ttl;
    }

    @Override
    public void save(AgentContext context) {
        try {
            String key = buildKey(context.getSessionId());
            String value = objectMapper.writeValueAsString(context);
            
            redisTemplate.opsForValue().set(key, value, ttl);
            redisTemplate.opsForSet().add(keyPrefix + "index", context.getSessionId());
            
            log.debug("Saved session to Redis: {}", context.getSessionId());
        } catch (JsonProcessingException e) {
            log.error("Failed to serialize session: {}", context.getSessionId(), e);
            throw new MemoryException("Failed to save session", e);
        }
    }

    @Override
    public AgentContext load(String sessionId) {
        try {
            String key = buildKey(sessionId);
            String value = redisTemplate.opsForValue().get(key);
            
            if (value == null) {
                log.debug("Session not found in Redis: {}", sessionId);
                return null;
            }
            
            AgentContext context = objectMapper.readValue(value, AgentContext.class);
            redisTemplate.expire(key, ttl);
            
            log.debug("Loaded session from Redis: {}", sessionId);
            return context;
        } catch (JsonProcessingException e) {
            log.error("Failed to deserialize session: {}", sessionId, e);
            return null;
        }
    }

    @Override
    public List<MemoryEntry> retrieve(String query, int limit) {
        // Redis 不支持语义检索，使用简单的会话 ID 前缀匹配
        Set<String> sessionIds = redisTemplate.opsForSet().members(keyPrefix + "index");
        if (sessionIds == null || sessionIds.isEmpty()) {
            return Collections.emptyList();
        }
        
        List<MemoryEntry> results = new ArrayList<>();
        for (String sessionId : sessionIds) {
            if (results.size() >= limit) break;
            
            AgentContext context = load(sessionId);
            if (context != null) {
                // 简单的关键词匹配
                if (context.getInput() != null && 
                    context.getInput().toLowerCase().contains(query.toLowerCase())) {
                    results.add(new MemoryEntry(
                            sessionId,
                            context.getInput(),
                            1.0,
                            Map.of("stepCount", context.getStepCount()),
                            context.getCreatedAt()
                    ));
                }
            }
        }
        
        return results;
    }

    @Override
    public void remember(String content, Map<String, Object> metadata) {
        // Redis 主要用于会话存储，remember 功能可以使用
        String sessionId = metadata != null ? 
                (String) metadata.get("sessionId") : "default";
        
        String key = keyPrefix + "memory:" + sessionId + ":" + System.currentTimeMillis();
        
        try {
            Map<String, Object> data = new HashMap<>();
            data.put("content", content);
            data.put("metadata", metadata);
            data.put("timestamp", Instant.now().toString());
            
            redisTemplate.opsForValue().set(key, objectMapper.writeValueAsString(data), ttl);
        } catch (JsonProcessingException e) {
            log.error("Failed to remember content", e);
        }
    }

    @Override
    public void delete(String sessionId) {
        String key = buildKey(sessionId);
        redisTemplate.delete(key);
        redisTemplate.opsForSet().remove(keyPrefix + "index", sessionId);
        log.debug("Deleted session from Redis: {}", sessionId);
    }

    @Override
    public void clear() {
        Set<String> sessionIds = redisTemplate.opsForSet().members(keyPrefix + "index");
        if (sessionIds != null && !sessionIds.isEmpty()) {
            List<String> keys = sessionIds.stream()
                    .map(this::buildKey)
                    .collect(Collectors.toList());
            redisTemplate.delete(keys);
            redisTemplate.delete(keyPrefix + "index");
            log.info("Cleared all sessions from Redis, count: {}", sessionIds.size());
        }
    }

    @Override
    public String getType() {
        return "redis-session";
    }

    /**
     * 获取所有会话 ID
     */
    public Set<String> getAllSessionIds() {
        Set<String> members = redisTemplate.opsForSet().members(keyPrefix + "index");
        return members != null ? members : Collections.emptySet();
    }

    /**
     * 检查会话是否存在
     */
    public boolean exists(String sessionId) {
        String key = buildKey(sessionId);
        return Boolean.TRUE.equals(redisTemplate.hasKey(key));
    }

    /**
     * 更新会话过期时间
     */
    public void updateTtl(String sessionId, Duration newTtl) {
        String key = buildKey(sessionId);
        redisTemplate.expire(key, newTtl);
    }

    /**
     * 获取会话列表（分页）
     */
    public List<SessionInfo> getSessionList(int page, int size) {
        Set<String> sessionIds = redisTemplate.opsForSet()
                .members(keyPrefix + "index");
        
        if (sessionIds == null || sessionIds.isEmpty()) {
            return Collections.emptyList();
        }
        
        return sessionIds.stream()
                .skip((long) page * size)
                .limit(size)
                .map(id -> {
                    AgentContext ctx = load(id);
                    return ctx != null ? SessionInfo.builder()
                            .sessionId(id)
                            .createdAt(ctx.getCreatedAt())
                            .lastAccessTime(getLastAccessTime(id))
                            .messageCount(ctx.getHistory().size())
                            .build() : null;
                })
                .filter(info -> info != null)
                .collect(Collectors.toList());
    }

    private String buildKey(String sessionId) {
        return keyPrefix + sessionId;
    }

    private long getLastAccessTime(String sessionId) {
        String key = buildKey(sessionId);
        Long ttl = redisTemplate.getExpire(key);
        if (ttl != null && ttl > 0) {
            return System.currentTimeMillis() - (this.ttl.getSeconds() - ttl) * 1000;
        }
        return System.currentTimeMillis();
    }

    // ============ 会话信息 ============

    public static class SessionInfo {
        private final String sessionId;
        private final Instant createdAt;
        private final long lastAccessTime;
        private final int messageCount;

        public SessionInfo(String sessionId, Instant createdAt, long lastAccessTime, int messageCount) {
            this.sessionId = sessionId;
            this.createdAt = createdAt;
            this.lastAccessTime = lastAccessTime;
            this.messageCount = messageCount;
        }

        public static SessionInfoBuilder builder() {
            return new SessionInfoBuilder();
        }

        public String getSessionId() { return sessionId; }
        public Instant getCreatedAt() { return createdAt; }
        public long getLastAccessTime() { return lastAccessTime; }
        public int getMessageCount() { return messageCount; }
    }

    public static class SessionInfoBuilder {
        private String sessionId;
        private Instant createdAt;
        private long lastAccessTime;
        private int messageCount;

        public SessionInfoBuilder sessionId(String sessionId) {
            this.sessionId = sessionId;
            return this;
        }

        public SessionInfoBuilder createdAt(Instant createdAt) {
            this.createdAt = createdAt;
            return this;
        }

        public SessionInfoBuilder lastAccessTime(long lastAccessTime) {
            this.lastAccessTime = lastAccessTime;
            return this;
        }

        public SessionInfoBuilder messageCount(int messageCount) {
            this.messageCount = messageCount;
            return this;
        }

        public SessionInfo build() {
            return new SessionInfo(sessionId, createdAt, lastAccessTime, messageCount);
        }
    }

    // ============ 异常 ============

    public static class MemoryException extends RuntimeException {
        public MemoryException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
