package com.agent.starter;

import com.agent.llm.LLMProvider;
import com.agent.llm.SpringAiLLMProvider;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * Agent 框架自动配置类
 * 
 * 自动配置 LLM 提供者和相关组件
 */
@Slf4j
@AutoConfiguration
@ConditionalOnClass(LLMProvider.class)
@EnableConfigurationProperties(AgentProperties.class)
public class AgentAutoConfiguration {
    
    /**
     * 创建 LLM 提供者
     * 如果应用中未定义则自动创建
     * 
     * @param chatClient Spring AI ChatClient
     * @return LLMProvider 实例
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnClass(ChatClient.class)
    public LLMProvider llmProvider(ChatClient chatClient) {
        log.info("Creating default LLMProvider");
        return new SpringAiLLMProvider(chatClient, "default");
    }
}
