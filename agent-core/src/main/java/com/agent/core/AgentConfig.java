package com.agent.core;

import lombok.Builder;
import lombok.Data;

import java.time.Duration;

/**
 * Agent 配置
 */
@Data
@Builder
public class AgentConfig {
    
    /**
     * Agent 名称
     */
    @Builder.Default
    private String name = "Agent";
    
    /**
     * Agent 描述
     */
    private String description;
    
    /**
     * 系统提示词
     */
    @Builder.Default
    private String systemPrompt = "You are a helpful AI assistant.";
    
    /**
     * 最大执行步骤
     */
    @Builder.Default
    private int maxSteps = 10;
    
    /**
     * 最大重试次数
     */
    @Builder.Default
    private int maxRetries = 3;
    
    /**
     * 超时时间
     */
    @Builder.Default
    private Duration timeout = Duration.ofSeconds(60);
    
    /**
     * 是否启用记忆
     */
    @Builder.Default
    private boolean memoryEnabled = true;
    
    /**
     * 是否流式输出
     */
    @Builder.Default
    private boolean streaming = false;
    
    /**
     * 温度参数
     */
    @Builder.Default
    private double temperature = 0.3;
    
    /**
     * 最大 Token
     */
    @Builder.Default
    private int maxTokens = 4096;
    
    /**
     * 是否启用工具调用
     */
    @Builder.Default
    private boolean toolsEnabled = true;
    
    /**
     * 是否启用推理
     */
    @Builder.Default
    private boolean reasoningEnabled = true;
    
    /**
     * 推理模式: cot, react, plan
     */
    @Builder.Default
    private String reasoningMode = "react";
    
    /**
     * 是否启用反思
     */
    @Builder.Default
    private boolean reflectionEnabled = true;
    
    /**
     * 默认配置
     */
    public static AgentConfig defaults() {
        return AgentConfig.builder().build();
    }
    
    /**
     * 创建 ReAct Agent 配置
     */
    public static AgentConfig react() {
        return AgentConfig.builder()
            .reasoningMode("react")
            .reasoningEnabled(true)
            .toolsEnabled(true)
            .maxSteps(15)
            .build();
    }
    
    /**
     * 创建 CoT Agent 配置
     */
    public static AgentConfig cot() {
        return AgentConfig.builder()
            .reasoningMode("cot")
            .reasoningEnabled(true)
            .toolsEnabled(false)
            .maxSteps(5)
            .build();
    }
}
