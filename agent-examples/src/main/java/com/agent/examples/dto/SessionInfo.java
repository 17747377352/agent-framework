package com.agent.examples.dto;

import lombok.Builder;
import lombok.Data;

import java.time.Instant;

/**
 * 会话信息 DTO
 */
@Data
@Builder
public class SessionInfo {
    
    /**
     * 会话 ID
     */
    private String sessionId;
    
    /**
     * 会话标题
     */
    private String title;
    
    /**
     * 消息数量
     */
    private int messageCount;
    
    /**
     * 创建时间
     */
    private Instant createdAt;
    
    /**
     * 最后更新时间
     */
    private Instant updatedAt;
}
