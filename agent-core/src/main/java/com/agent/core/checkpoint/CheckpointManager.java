package com.agent.core.checkpoint;

import com.agent.core.Agent;
import com.agent.core.AgentContext;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Builder;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * 断点续传管理器
 * 
 * 功能：
 * 1. 保存 Agent 执行状态（Checkpoint）
 * 2. 从 Checkpoint 恢复执行
 * 3. 自动清理过期 Checkpoint
 * 4. 支持磁盘和内存两种存储方式
 */
@Slf4j
public class CheckpointManager {

    private final Path checkpointDir;
    private final ObjectMapper objectMapper;
    private final CheckpointConfig config;

    public CheckpointManager() {
        this(CheckpointConfig.defaults());
    }

    public CheckpointManager(CheckpointConfig config) {
        this.config = config;
        this.checkpointDir = Paths.get(config.getStoragePath());
        this.objectMapper = new ObjectMapper();
        this.objectMapper.findAndRegisterModules();
        
        // 确保目录存在
        try {
            Files.createDirectories(checkpointDir);
        } catch (IOException e) {
            log.error("Failed to create checkpoint directory: {}", checkpointDir, e);
            throw new CheckpointException("Failed to create checkpoint directory", e);
        }
    }

    /**
     * 创建 Checkpoint
     */
    public Checkpoint save(AgentContext context, String checkpointId) {
        return save(context, checkpointId, null);
    }

    /**
     * 创建 Checkpoint（带元数据）
     */
    public Checkpoint save(AgentContext context, String checkpointId, Map<String, Object> metadata) {
        try {
            String sessionId = context.getSessionId();
            String fileName = buildFileName(sessionId, checkpointId);
            Path filePath = checkpointDir.resolve(fileName);

            CheckpointData data = CheckpointData.builder()
                    .checkpointId(checkpointId)
                    .sessionId(sessionId)
                    .timestamp(Instant.now())
                    .context(context)
                    .stepCount(context.getStepCount())
                    .input(context.getInput())
                    .output(context.getOutput())
                    .metadata(metadata != null ? metadata : new HashMap<>())
                    .build();

            objectMapper.writeValue(filePath.toFile(), data);
            
            log.info("Checkpoint saved: {} for session {}", checkpointId, sessionId);
            
            // 清理旧 checkpoint
            if (config.isAutoCleanup()) {
                cleanupOldCheckpoints(sessionId);
            }

            return Checkpoint.builder()
                    .id(checkpointId)
                    .sessionId(sessionId)
                    .timestamp(data.getTimestamp())
                    .filePath(filePath)
                    .build();
                    
        } catch (IOException e) {
            log.error("Failed to save checkpoint: {}", checkpointId, e);
            throw new CheckpointException("Failed to save checkpoint", e);
        }
    }

    /**
     * 加载 Checkpoint
     */
    public AgentContext load(String checkpointId) {
        return load(null, checkpointId);
    }

    /**
     * 加载 Checkpoint（指定会话）
     */
    public AgentContext load(String sessionId, String checkpointId) {
        try {
            Path filePath = findCheckpointFile(sessionId, checkpointId);
            if (filePath == null || !Files.exists(filePath)) {
                throw new CheckpointException("Checkpoint not found: " + checkpointId, null);
            }

            CheckpointData data = objectMapper.readValue(filePath.toFile(), CheckpointData.class);
            
            log.info("Checkpoint loaded: {} for session {}", checkpointId, data.getSessionId());
            
            return data.getContext();
            
        } catch (IOException e) {
            log.error("Failed to load checkpoint: {}", checkpointId, e);
            throw new CheckpointException("Failed to load checkpoint", e);
        }
    }

    /**
     * 恢复 Agent 执行
     */
    public void resume(Agent agent, String checkpointId) {
        AgentContext context = load(checkpointId);
        resume(agent, context);
    }

    /**
     * 恢复 Agent 执行（带上下文）
     */
    public void resume(Agent agent, AgentContext context) {
        log.info("Resuming agent execution from step {} for session {}", 
                context.getStepCount(), context.getSessionId());
        
        // 恢复上下文到 Agent
        agent.execute(context);
    }

    /**
     * 列出所有 Checkpoint
     */
    public List<Checkpoint> listCheckpoints() {
        return listCheckpoints(null);
    }

    /**
     * 列出指定会话的 Checkpoint
     */
    public List<Checkpoint> listCheckpoints(String sessionId) {
        List<Checkpoint> checkpoints = new ArrayList<>();
        
        try (Stream<Path> paths = Files.list(checkpointDir)) {
            paths.filter(Files::isRegularFile)
                 .filter(p -> p.toString().endsWith(".json"))
                 .forEach(p -> {
                     try {
                         CheckpointInfo info = parseFileName(p.getFileName().toString());
                         if (info != null && (sessionId == null || sessionId.equals(info.sessionId))) {
                             checkpoints.add(Checkpoint.builder()
                                     .id(info.checkpointId)
                                     .sessionId(info.sessionId)
                                     .filePath(p)
                                     .timestamp(Files.getLastModifiedTime(p).toInstant())
                                     .build());
                         }
                     } catch (IOException e) {
                         log.warn("Failed to read checkpoint file: {}", p);
                     }
                 });
        } catch (IOException e) {
            log.error("Failed to list checkpoints", e);
        }
        
        return checkpoints.stream()
                .sorted(Comparator.comparing(Checkpoint::getTimestamp).reversed())
                .collect(Collectors.toList());
    }

    /**
     * 删除 Checkpoint
     */
    public void delete(String checkpointId) {
        delete(null, checkpointId);
    }

    /**
     * 删除 Checkpoint（指定会话）
     */
    public void delete(String sessionId, String checkpointId) {
        try {
            Path filePath = findCheckpointFile(sessionId, checkpointId);
            if (filePath != null && Files.exists(filePath)) {
                Files.delete(filePath);
                log.info("Checkpoint deleted: {}", checkpointId);
            }
        } catch (IOException e) {
            log.error("Failed to delete checkpoint: {}", checkpointId, e);
            throw new CheckpointException("Failed to delete checkpoint", e);
        }
    }

    /**
     * 清理指定会话的旧 Checkpoint
     */
    public void cleanupOldCheckpoints(String sessionId) {
        List<Checkpoint> checkpoints = listCheckpoints(sessionId);
        
        if (checkpoints.size() <= config.getMaxCheckpointsPerSession()) {
            return;
        }
        
        // 保留最新的 N 个
        List<Checkpoint> toDelete = checkpoints.subList(
                config.getMaxCheckpointsPerSession(), 
                checkpoints.size()
        );
        
        for (Checkpoint cp : toDelete) {
            try {
                Files.deleteIfExists(cp.getFilePath());
                log.debug("Old checkpoint cleaned up: {}", cp.getId());
            } catch (IOException e) {
                log.warn("Failed to cleanup checkpoint: {}", cp.getId());
            }
        }
    }

    /**
     * 清理所有过期 Checkpoint
     */
    public void cleanupExpiredCheckpoints() {
        Instant cutoff = Instant.now().minus(config.getRetentionPeriod());
        
        try (Stream<Path> paths = Files.list(checkpointDir)) {
            paths.filter(Files::isRegularFile)
                 .filter(p -> p.toString().endsWith(".json"))
                 .forEach(p -> {
                     try {
                         Instant modified = Files.getLastModifiedTime(p).toInstant();
                         if (modified.isBefore(cutoff)) {
                             Files.delete(p);
                             log.debug("Expired checkpoint cleaned up: {}", p.getFileName());
                         }
                     } catch (IOException e) {
                         log.warn("Failed to cleanup checkpoint: {}", p);
                     }
                 });
        } catch (IOException e) {
            log.error("Failed to cleanup expired checkpoints", e);
        }
    }

    /**
     * 获取最后 checkpoint
     */
    public Optional<Checkpoint> getLastCheckpoint(String sessionId) {
        return listCheckpoints(sessionId).stream().findFirst();
    }

    // ============ 私有方法 ============

    private String buildFileName(String sessionId, String checkpointId) {
        String timestamp = DateTimeFormatter.ISO_INSTANT.format(Instant.now());
        return String.format("%s_%s_%s.json", sessionId, checkpointId, timestamp);
    }

    private Path findCheckpointFile(String sessionId, String checkpointId) {
        if (sessionId != null) {
            // 精确查找
            try (Stream<Path> paths = Files.list(checkpointDir)) {
                return paths.filter(p -> p.getFileName().toString().startsWith(sessionId + "_" + checkpointId))
                           .findFirst()
                           .orElse(null);
            } catch (IOException e) {
                return null;
            }
        } else {
            // 模糊查找
            return listCheckpoints().stream()
                    .filter(cp -> cp.getId().equals(checkpointId))
                    .findFirst()
                    .map(Checkpoint::getFilePath)
                    .orElse(null);
        }
    }

    private CheckpointInfo parseFileName(String fileName) {
        // 格式: sessionId_checkpointId_timestamp.json
        String[] parts = fileName.replace(".json", "").split("_", 3);
        if (parts.length >= 2) {
            return new CheckpointInfo(parts[0], parts[1]);
        }
        return null;
    }

    // ============ 数据类 ============

    @Data
    @Builder
    public static class CheckpointConfig {
        private String storagePath;           // 存储路径
        private int maxCheckpointsPerSession; // 每会话最大 checkpoint 数
        private java.time.Duration retentionPeriod;  // 保留期
        private boolean autoCleanup;          // 自动清理

        public static CheckpointConfig defaults() {
            return CheckpointConfig.builder()
                    .storagePath("./checkpoints")
                    .maxCheckpointsPerSession(10)
                    .retentionPeriod(java.time.Duration.ofDays(7))
                    .autoCleanup(true)
                    .build();
        }
    }

    @Data
    @Builder
    public static class Checkpoint {
        private String id;
        private String sessionId;
        private Instant timestamp;
        private Path filePath;
    }

    @Data
    @Builder
    public static class CheckpointData {
        private String checkpointId;
        private String sessionId;
        private Instant timestamp;
        private AgentContext context;
        private int stepCount;
        private String input;
        private String output;
        private Map<String, Object> metadata;
    }

    private record CheckpointInfo(String sessionId, String checkpointId) {}

    // ============ 异常类 ============

    public static class CheckpointException extends RuntimeException {
        public CheckpointException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
