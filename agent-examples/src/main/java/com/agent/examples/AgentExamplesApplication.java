package com.agent.examples;

import com.agent.llm.LLMProvider;
import com.agent.llm.SpringAiLLMProvider;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

/**
 * Agent 框架示例应用启动类
 * 
 * 演示如何使用 Agent 框架构建智能应用
 */
@Slf4j
@SpringBootApplication
public class AgentExamplesApplication {
    
    /**
     * 从配置文件读取 API Key
     */
    @Value("${spring.ai.dashscope.api-key:}")
    private String apiKey;
    
    public static void main(String[] args) {
        SpringApplication.run(AgentExamplesApplication.class, args);
    }
    
    /**
     * 创建 LLM 提供者
     * 使用 Spring AI 的 ChatClient
     */
    @Bean
    public LLMProvider llmProvider(ChatClient.Builder chatClientBuilder) {
        ChatClient chatClient = chatClientBuilder.build();
        return new SpringAiLLMProvider(chatClient, "qwen-turbo");
    }
    
    /**
     * 命令行运行示例
     * 启动后自动运行一些示例问题
     */
    @Bean
    public CommandLineRunner demo(LLMProvider llmProvider) {
        return args -> {
            log.info("========================================");
            log.info("     Agent Framework Demo Started");
            log.info("========================================");
            
            // 检查 API Key 是否配置
            if (apiKey == null || apiKey.isEmpty()) {
                log.warn("警告: 未配置 DashScope API Key");
                log.info("请在 application.yml 中配置:");
                log.info("  spring:");
                log.info("    ai:");
                log.info("      dashscope:");
                log.info("        api-key: your-api-key");
                log.info("演示结束");
                return;
            }
            
            // 创建 MathAgent
            MathAgent mathAgent = MathAgent.create(llmProvider);
            
            // 示例问题
            String[] questions = {
                "计算 123 + 456 等于多少？",
                "一个长方形长 10 米，宽 5 米，面积是多少平方米？",
                "如果 3 个苹果 12 元，5 个苹果多少钱？"
            };
            
            for (String question : questions) {
                log.info("\n----------------------------------------");
                log.info("问题: {}", question);
                log.info("----------------------------------------");
                
                try {
                    String answer = mathAgent.execute(question);
                    log.info("答案: {}", answer);
                } catch (Exception e) {
                    log.error("解题失败", e);
                }
            }
            
            log.info("\n========================================");
            log.info("     Agent Framework Demo Completed");
            log.info("========================================");
        };
    }
}
