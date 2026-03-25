package com.agent.examples.dto;

import lombok.Data;

/**
 * Agent 配置 DTO
 */
@Data
public class AgentConfigDTO {
    
    /**
     * Agent 名称
     */
    private String name;
    
    /**
     * Agent 描述
     */
    private String description;
    
    /**
     * 系统提示词
     */
    private String systemPrompt;
    
    /**
     * 最大执行步骤
     */
    private int maxSteps;
    
    /**
     * 温度参数
     */
    private double temperature;
    
    /**
     * 最大 Token
     */
    private int maxTokens;
    
    /**
     * 是否启用记忆
     */
    private boolean memoryEnabled;
    
    /**
     * 是否启用工具调用
     */
    private boolean toolsEnabled;
    
    /**
     * 是否启用推理
     */
    private boolean reasoningEnabled;
    
    /**
     * 推理模式: cot, react
     */
    private String reasoningMode;
    
    /**
     * 模型名称
     */
    private String model;
}
