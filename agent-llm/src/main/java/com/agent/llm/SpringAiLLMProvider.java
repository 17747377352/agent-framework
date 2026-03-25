package com.agent.llm;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.embedding.EmbeddingModel;
import reactor.core.publisher.Flux;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 基于 Spring AI 的 LLM 提供者实现
 * 支持对话、流式输出、嵌入向量生成
 */
@Slf4j
@RequiredArgsConstructor
public class SpringAiLLMProvider implements LLMProvider {
    
    /**
     * Spring AI ChatClient，用于对话
     */
    private final ChatClient chatClient;
    
    /**
     * Spring AI EmbeddingModel，用于生成向量
     */
    private final EmbeddingModel embeddingModel;
    
    /**
     * 模型名称
     */
    private final String modelName;
    
    /**
     * 默认构造函数（无嵌入模型）
     */
    public SpringAiLLMProvider(ChatClient chatClient, String modelName) {
        this(chatClient, null, modelName);
    }
    
    /**
     * 单轮对话
     * 
     * @param message 用户输入消息
     * @return AI 回复内容
     */
    @Override
    public String chat(String message) {
        log.debug("Chat request: {}", message);
        try {
            // 使用 ChatClient 的 fluent API 进行对话
            String response = chatClient.prompt()
                .user(message)
                .call()
                .content();
            log.debug("Chat response: {}", response);
            return response;
        } catch (Exception e) {
            log.error("Chat failed", e);
            throw new LLMException("Failed to get chat response", e);
        }
    }
    
    /**
     * 带历史上下文的对话
     * 
     * @param messages 历史消息列表
     * @return AI 回复内容
     */
    @Override
    public String chat(List<ChatMessage> messages) {
        log.debug("Chat with history, message count: {}", messages.size());
        try {
            // 转换消息格式
            List<Message> springMessages = convertMessages(messages);
            
            // 构建 Prompt 并调用
            String response = chatClient.prompt()
                .messages(springMessages)
                .call()
                .content();
            
            log.debug("Chat response: {}", response);
            return response;
        } catch (Exception e) {
            log.error("Chat with history failed", e);
            throw new LLMException("Failed to get chat response", e);
        }
    }
    
    /**
     * 带参数的对话
     * 
     * @param message 用户消息
     * @param options 对话选项（温度、最大token等）
     * @return AI 回复内容
     */
    @Override
    public String chat(String message, ChatOptions options) {
        log.debug("Chat with options: {}", options);
        try {
            // 构建 Spring AI 的 ChatOptions
            org.springframework.ai.chat.prompt.ChatOptions chatOptions = 
                org.springframework.ai.chat.prompt.ChatOptions.builder()
                    .temperature(options.temperature())
                    .maxTokens(options.maxTokens())
                    .topP(options.topP())
                    .build();
            
            String response = chatClient.prompt()
                .user(message)
                .options(chatOptions)
                .call()
                .content();
            
            log.debug("Chat response: {}", response);
            return response;
        } catch (Exception e) {
            log.error("Chat with options failed", e);
            throw new LLMException("Failed to get chat response", e);
        }
    }
    
    /**
     * 流式对话
     * 
     * @param message 用户消息
     * @return 流式响应
     */
    @Override
    public Flux<String> chatStream(String message) {
        log.debug("Stream chat request: {}", message);
        try {
            return chatClient.prompt()
                .user(message)
                .stream()
                .content();
        } catch (Exception e) {
            log.error("Stream chat failed", e);
            return Flux.error(new LLMException("Failed to get stream response", e));
        }
    }
    
    /**
     * 流式对话（带历史）
     * 
     * @param messages 历史消息列表
     * @return 流式响应
     */
    @Override
    public Flux<String> chatStream(List<ChatMessage> messages) {
        log.debug("Stream chat with history, message count: {}", messages.size());
        try {
            List<Message> springMessages = convertMessages(messages);
            
            return chatClient.prompt()
                .messages(springMessages)
                .stream()
                .content();
        } catch (Exception e) {
            log.error("Stream chat with history failed", e);
            return Flux.error(new LLMException("Failed to get stream response", e));
        }
    }
    
    /**
     * 函数调用（工具调用）
     * 注意：此实现简化处理，实际应根据具体模型支持情况实现
     * 
     * @param messages 历史消息
     * @param functions 可用函数定义
     * @return 函数调用响应
     */
    @Override
    public FunctionCallResponse callFunction(List<ChatMessage> messages, List<FunctionDefinition> functions) {
        log.debug("Function call with {} functions", functions.size());
        
        // 构建函数提示
        StringBuilder functionPrompt = new StringBuilder();
        functionPrompt.append("Available functions:\n");
        for (FunctionDefinition func : functions) {
            functionPrompt.append("- ").append(func.name())
                .append(": ").append(func.description()).append("\n");
        }
        functionPrompt.append("\nIf you need to use a function, respond in this format:\n");
        functionPrompt.append("FUNCTION_CALL: {\"name\": \"function_name\", \"arguments\": {...}}\n");
        functionPrompt.append("Otherwise, provide a direct answer.\n");
        
        // 添加函数提示到消息
        List<ChatMessage> augmentedMessages = new ArrayList<>(messages);
        augmentedMessages.add(ChatMessage.system(functionPrompt.toString()));
        
        String response = chat(augmentedMessages);
        
        // 解析函数调用
        if (response.contains("FUNCTION_CALL:")) {
            String json = response.substring(response.indexOf("FUNCTION_CALL:") + 14).trim();
            // 简化解析，实际应使用 JSON 解析
            return new FunctionCallResponse("function", json, null);
        }
        
        return new FunctionCallResponse(null, null, response);
    }
    
    /**
     * 获取文本的嵌入向量
     * 
     * @param text 输入文本
     * @return 向量列表
     */
    @Override
    public List<Double> embed(String text) {
        if (embeddingModel == null) {
            throw new LLMException("Embedding model not configured");
        }
        
        log.debug("Embedding request: {} chars", text.length());
        try {
            float[] embeddings = embeddingModel.embed(text);
            return convertToDoubleList(embeddings);
        } catch (Exception e) {
            log.error("Embedding failed", e);
            throw new LLMException("Failed to generate embedding", e);
        }
    }
    
    /**
     * 批量获取嵌入向量
     * 
     * @param texts 文本列表
     * @return 向量列表的列表
     */
    @Override
    public List<List<Double>> embed(List<String> texts) {
        if (embeddingModel == null) {
            throw new LLMException("Embedding model not configured");
        }
        
        log.debug("Batch embedding request: {} texts", texts.size());
        try {
            return texts.stream()
                .map(this::embed)
                .collect(Collectors.toList());
        } catch (Exception e) {
            log.error("Batch embedding failed", e);
            throw new LLMException("Failed to generate embeddings", e);
        }
    }
    
    /**
     * 获取模型名称
     */
    @Override
    public String getModelName() {
        return modelName;
    }
    
    /**
     * 检查 LLM 服务是否可用
     */
    @Override
    public boolean isAvailable() {
        try {
            chat("test");
            return true;
        } catch (Exception e) {
            return false;
        }
    }
    
    /**
     * 将自定义消息格式转换为 Spring AI 消息格式
     * 
     * @param messages 自定义消息列表
     * @return Spring AI 消息列表
     */
    private List<Message> convertMessages(List<ChatMessage> messages) {
        List<Message> result = new ArrayList<>();
        for (ChatMessage msg : messages) {
            switch (msg.role().toLowerCase()) {
                case "system" -> result.add(new SystemMessage(msg.content()));
                case "user" -> result.add(new UserMessage(msg.content()));
                case "assistant" -> result.add(new AssistantMessage(msg.content()));
                default -> result.add(new UserMessage(msg.content()));
            }
        }
        return result;
    }
    
    /**
     * 将 float 数组转换为 Double 列表
     */
    private List<Double> convertToDoubleList(float[] floats) {
        List<Double> result = new ArrayList<>(floats.length);
        for (float f : floats) {
            result.add((double) f);
        }
        return result;
    }
    
    /**
     * LLM 异常
     */
    public static class LLMException extends RuntimeException {
        public LLMException(String message, Throwable cause) {
            super(message, cause);
        }
        
        public LLMException(String message) {
            super(message);
        }
    }
}
