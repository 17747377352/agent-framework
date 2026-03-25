package com.agent.core;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * 记忆接口
 * 提供 Agent 的记忆存储和检索能力
 */
public interface Memory {
    
    /**
     * 保存上下文到记忆
     * 
     * @param context Agent 上下文
     */
    void save(AgentContext context);
    
    /**
     * 加载会话记忆
     * 
     * @param sessionId 会话ID
     * @return 恢复的上下文，不存在返回 null
     */
    AgentContext load(String sessionId);
    
    /**
     * 检索相关记忆
     * 基于语义相似性检索与查询相关的历史记忆
     * 
     * @param query 查询文本
     * @param limit 返回结果数量限制
     * @return 相关记忆列表
     */
    List<MemoryEntry> retrieve(String query, int limit);
    
    /**
     * 添加文本到长期记忆
     * 
     * @param content 文本内容
     * @param metadata 元数据
     */
    void remember(String content, Map<String, Object> metadata);
    
    /**
     * 删除会话记忆
     * 
     * @param sessionId 会话ID
     */
    void delete(String sessionId);
    
    /**
     * 清空所有记忆
     */
    void clear();
    
    /**
     * 获取记忆类型
     * 
     * @return 记忆类型标识
     */
    String getType();
    
    /**
     * 记忆条目
     */
    record MemoryEntry(
        String id,
        String content,
        double score,
        Map<String, Object> metadata,
        Instant timestamp
    ) {
        /**
         * 获取内容摘要
         */
        public String getSummary(int maxLength) {
            if (content == null) return "";
            if (content.length() <= maxLength) return content;
            return content.substring(0, maxLength) + "...";
        }
        
        @Override
        public String toString() {
            return String.format("Memory[score=%.3f, content=%s]", score, getSummary(100));
        }
    }
}
