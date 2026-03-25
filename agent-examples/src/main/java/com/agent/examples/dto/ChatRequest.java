package com.agent.examples.dto;

import lombok.Data;

import java.util.Map;

/**
 * 聊天请求 DTO
 */
@Data
public class ChatRequest {
    
    /**
     * 用户消息
     */
    private String message;
    
    /**
     * 会话 ID（可选，不传则创建新会话）
     */
    private String sessionId;
    
    /**
     * 配置覆盖（可选）
     */
    private Map<String, Object> configOverrides;
    
    /**
     * 是否启用流式输出
     */
    private boolean streaming = false;
}
