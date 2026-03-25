package com.agent.starter;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Agent 框架配置属性
 */
@Data
@ConfigurationProperties(prefix = "agent")
public class AgentProperties {
    
    /**
     * 是否启用 Agent 框架
     */
    private boolean enabled = true;
    
    /**
     * 默认 Agent 配置
     */
    private AgentConfig config = new AgentConfig();
    
    /**
     * Agent 配置内部类
     */
    @Data
    public static class AgentConfig {
        /**
         * 最大执行步骤
         */
        private int maxSteps = 10;
        
        /**
         * 是否启用记忆
         */
        private boolean memoryEnabled = true;
        
        /**
         * 推理模式: cot, react
         */
        private String reasoningMode = "react";
        
        /**
         * 温度参数
         */
        private double temperature = 0.3;
        
        /**
         * 最大 Token
         */
        private int maxTokens = 4096;
    }
}
