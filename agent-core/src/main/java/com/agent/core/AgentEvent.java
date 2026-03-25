package com.agent.core;

import lombok.Builder;
import lombok.Data;

import java.time.Instant;

/**
 * Agent 事件
 */
@Data
@Builder
public class AgentEvent {
    
    public enum Type {
        START,           // 开始执行
        PERCEPTION,      // 感知阶段
        REASONING,       // 推理阶段
        DECISION,        // 决策阶段
        EXECUTION,       // 执行阶段
        FEEDBACK,        // 反馈阶段
        COMPLETE,        // 完成
        ERROR            // 错误
    }
    
    private final String eventId;
    private final String sessionId;
    private final String agentId;
    private final Type type;
    private final Instant timestamp;
    private final AgentContext context;
    private final Object data;
    private final Throwable error;
    
    /**
     * 创建开始事件
     */
    public static AgentEvent start(AgentContext context) {
        return AgentEvent.builder()
            .eventId(generateId())
            .sessionId(context.getSessionId())
            .type(Type.START)
            .timestamp(Instant.now())
            .context(context)
            .build();
    }
    
    /**
     * 创建感知事件
     */
    public static AgentEvent perception(AgentContext context) {
        return AgentEvent.builder()
            .eventId(generateId())
            .sessionId(context.getSessionId())
            .type(Type.PERCEPTION)
            .timestamp(Instant.now())
            .context(context)
            .build();
    }
    
    /**
     * 创建推理事件
     */
    public static AgentEvent reasoning(AgentContext context) {
        return AgentEvent.builder()
            .eventId(generateId())
            .sessionId(context.getSessionId())
            .type(Type.REASONING)
            .timestamp(Instant.now())
            .context(context)
            .build();
    }
    
    /**
     * 创建决策事件
     */
    public static AgentEvent decision(AgentContext context) {
        return AgentEvent.builder()
            .eventId(generateId())
            .sessionId(context.getSessionId())
            .type(Type.DECISION)
            .timestamp(Instant.now())
            .context(context)
            .build();
    }
    
    /**
     * 创建执行事件
     */
    public static AgentEvent execution(AgentContext context) {
        return AgentEvent.builder()
            .eventId(generateId())
            .sessionId(context.getSessionId())
            .type(Type.EXECUTION)
            .timestamp(Instant.now())
            .context(context)
            .build();
    }
    
    /**
     * 创建反馈事件
     */
    public static AgentEvent feedback(AgentContext context) {
        return AgentEvent.builder()
            .eventId(generateId())
            .sessionId(context.getSessionId())
            .type(Type.FEEDBACK)
            .timestamp(Instant.now())
            .context(context)
            .build();
    }
    
    /**
     * 创建完成事件
     */
    public static AgentEvent complete(AgentContext context, Object result) {
        return AgentEvent.builder()
            .eventId(generateId())
            .sessionId(context.getSessionId())
            .type(Type.COMPLETE)
            .timestamp(Instant.now())
            .context(context)
            .data(result)
            .build();
    }
    
    /**
     * 创建错误事件
     */
    public static AgentEvent error(AgentContext context, Throwable error) {
        return AgentEvent.builder()
            .eventId(generateId())
            .sessionId(context.getSessionId())
            .type(Type.ERROR)
            .timestamp(Instant.now())
            .context(context)
            .error(error)
            .build();
    }
    
    private static String generateId() {
        return "evt-" + System.currentTimeMillis();
    }
}
