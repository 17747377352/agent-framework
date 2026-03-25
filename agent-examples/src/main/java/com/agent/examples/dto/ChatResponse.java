package com.agent.examples.dto;

import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.List;

/**
 * 聊天响应 DTO
 */
@Data
@Builder
public class ChatResponse {
    
    /**
     * 响应类型：message, step, error, complete
     */
    private String type;
    
    /**
     * 会话 ID
     */
    private String sessionId;
    
    /**
     * 消息内容
     */
    private String content;
    
    /**
     * ReAct 步骤信息（当 type=step 时）
     */
    private ReActStepInfo stepInfo;
    
    /**
     * 发送者：user, agent
     */
    private String role;
    
    /**
     * 时间戳
     */
    private Instant timestamp;
    
    /**
     * 错误信息（当 type=error 时）
     */
    private String error;
    
    /**
     * ReAct 步骤信息
     */
    @Data
    @Builder
    public static class ReActStepInfo {
        /**
         * 步骤序号
         */
        private int stepNumber;
        
        /**
         * 步骤类型：thought, action, observation
         */
        private String stepType;
        
        /**
         * 思考内容
         */
        private String thought;
        
        /**
         * 工具名称
         */
        private String toolName;
        
        /**
         * 工具参数（JSON 字符串）
         */
        private String toolParams;
        
        /**
         * 观察结果
         */
        private String observation;
        
        /**
         * 步骤状态：running, completed, error
         */
        private String status;
        
        /**
         * 耗时（毫秒）
         */
        private long duration;
    }
    
    /**
     * 创建消息响应
     */
    public static ChatResponse message(String sessionId, String content, String role) {
        return ChatResponse.builder()
                .type("message")
                .sessionId(sessionId)
                .content(content)
                .role(role)
                .timestamp(Instant.now())
                .build();
    }
    
    /**
     * 创建步骤响应
     */
    public static ChatResponse step(String sessionId, ReActStepInfo stepInfo) {
        return ChatResponse.builder()
                .type("step")
                .sessionId(sessionId)
                .stepInfo(stepInfo)
                .timestamp(Instant.now())
                .build();
    }
    
    /**
     * 创建完成响应
     */
    public static ChatResponse complete(String sessionId) {
        return ChatResponse.builder()
                .type("complete")
                .sessionId(sessionId)
                .timestamp(Instant.now())
                .build();
    }
    
    /**
     * 创建错误响应
     */
    public static ChatResponse error(String sessionId, String error) {
        return ChatResponse.builder()
                .type("error")
                .sessionId(sessionId)
                .error(error)
                .timestamp(Instant.now())
                .build();
    }
}
