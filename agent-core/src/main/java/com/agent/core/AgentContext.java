package com.agent.core;

import com.agent.execution.ToolResult;
import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Agent 上下文容器
 * 存储 Agent 执行过程中的状态、记忆、历史等信息
 */
@Data
@Builder
public class AgentContext {
    
    /**
     * 会话唯一标识
     */
    private final String sessionId;
    
    /**
     * 创建时间
     */
    @Builder.Default
    private final Instant createdAt = Instant.now();
    
    /**
     * 当前输入
     */
    private String input;
    
    /**
     * 原始输入（未处理）
     */
    private String rawInput;
    
    /**
     * 当前输出
     */
    private String output;
    
    /**
     * 对话历史
     */
    @Builder.Default
    private List<Message> history = new ArrayList<>();
    
    /**
     * 记忆系统
     */
    private Memory memory;
    
    /**
     * 执行步骤计数
     */
    @Builder.Default
    private int stepCount = 0;
    
    /**
     * 最大执行步骤（防止无限循环）
     */
    @Builder.Default
    private int maxSteps = 10;
    
    /**
     * 工具执行历史
     */
    @Builder.Default
    private List<ToolExecution> toolExecutions = new ArrayList<>();
    
    /**
     * 额外属性（用于扩展）
     */
    @Builder.Default
    private Map<String, Object> attributes = new ConcurrentHashMap<>();
    
    /**
     * Agent 配置
     */
    private AgentConfig config;
    
    /**
     * 是否已完成
     */
    @Builder.Default
    private boolean finished = false;
    
    /**
     * 完成原因
     */
    private String finishReason;
    
    /**
     * 添加上下文消息
     */
    public void addMessage(String role, String content) {
        history.add(Message.builder()
            .role(role)
            .content(content)
            .timestamp(Instant.now())
            .build());
    }
    
    /**
     * 添加工具执行记录
     */
    public void addToolExecution(String toolName, String params, ToolResult result) {
        toolExecutions.add(ToolExecution.builder()
            .step(stepCount)
            .toolName(toolName)
            .params(params)
            .result(result)
            .timestamp(Instant.now())
            .build());
    }
    
    /**
     * 增加步骤计数
     */
    public void incrementStep() {
        stepCount++;
    }
    
    /**
     * 检查是否超过最大步骤
     */
    public boolean isMaxStepsReached() {
        return stepCount >= maxSteps;
    }
    
    /**
     * 设置属性
     */
    public void setAttribute(String key, Object value) {
        attributes.put(key, value);
    }
    
    /**
     * 获取属性
     */
    @SuppressWarnings("unchecked")
    public <T> T getAttribute(String key) {
        return (T) attributes.get(key);
    }
    
    /**
     * 标记完成
     */
    public void finish(String reason) {
        this.finished = true;
        this.finishReason = reason;
    }
    
    /**
     * 获取最后一次工具执行
     */
    public ToolExecution getLastToolExecution() {
        if (toolExecutions.isEmpty()) {
            return null;
        }
        return toolExecutions.get(toolExecutions.size() - 1);
    }
    
    /**
     * 获取完整对话历史作为文本
     */
    public String getHistoryAsText() {
        StringBuilder sb = new StringBuilder();
        for (Message msg : history) {
            sb.append("[").append(msg.getRole()).append("]: ")
              .append(msg.getContent()).append("\n");
        }
        return sb.toString();
    }
    
    /**
     * 创建新的上下文
     */
    public static AgentContext create(String sessionId) {
        return AgentContext.builder()
            .sessionId(sessionId != null ? sessionId : UUID.randomUUID().toString())
            .build();
    }
    
    /**
     * 消息记录
     */
    @Data
    @Builder
    public static class Message {
        private String role;      // user, assistant, system, tool
        private String content;
        private Instant timestamp;
    }
    
    /**
     * 工具执行记录
     */
    @Data
    @Builder
    public static class ToolExecution {
        private int step;
        private String toolName;
        private String params;
        private ToolResult result;
        private Instant timestamp;
    }
}
