package com.agent.llm;

import reactor.core.publisher.Flux;

import java.util.List;
import java.util.Map;

/**
 * LLM 提供者接口
 */
public interface LLMProvider {
    
    /**
     * 单轮对话
     */
    String chat(String message);
    
    /**
     * 带历史上下文的对话
     */
    String chat(List<ChatMessage> messages);
    
    /**
     * 带参数的对话
     */
    String chat(String message, ChatOptions options);
    
    /**
     * 流式对话
     */
    Flux<String> chatStream(String message);
    
    /**
     * 流式对话（带历史）
     */
    Flux<String> chatStream(List<ChatMessage> messages);
    
    /**
     * 函数调用
     */
    FunctionCallResponse callFunction(List<ChatMessage> messages, List<FunctionDefinition> functions);
    
    /**
     * 获取嵌入向量
     */
    List<Double> embed(String text);
    
    /**
     * 批量获取嵌入向量
     */
    List<List<Double>> embed(List<String> texts);
    
    /**
     * 获取模型名称
     */
    String getModelName();
    
    /**
     * 检查是否可用
     */
    boolean isAvailable();
    
    /**
     * 聊天消息
     */
    record ChatMessage(String role, String content) {
        public static ChatMessage system(String content) {
            return new ChatMessage("system", content);
        }
        
        public static ChatMessage user(String content) {
            return new ChatMessage("user", content);
        }
        
        public static ChatMessage assistant(String content) {
            return new ChatMessage("assistant", content);
        }
    }
    
    /**
     * 聊天选项
     */
    record ChatOptions(
        Double temperature,
        Integer maxTokens,
        Double topP,
        Map<String, Object> additional
    ) {
        public static ChatOptions defaults() {
            return new ChatOptions(0.3, 4096, 1.0, null);
        }
        
        public ChatOptions withTemperature(double temperature) {
            return new ChatOptions(temperature, maxTokens, topP, additional);
        }
        
        public ChatOptions withMaxTokens(int maxTokens) {
            return new ChatOptions(temperature, maxTokens, topP, additional);
        }
    }
    
    /**
     * 函数定义
     */
    record FunctionDefinition(
        String name,
        String description,
        Map<String, Object> parameters
    ) {}
    
    /**
     * 函数调用响应
     */
    record FunctionCallResponse(
        String name,
        String arguments,
        String content
    ) {
        public boolean isFunctionCall() {
            return name != null && !name.isEmpty();
        }
    }
}
