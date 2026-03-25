package com.agent.memory;

import com.agent.core.AgentContext;
import com.agent.core.Memory;
import lombok.extern.slf4j.Slf4j;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * 基于内存的记忆实现
 * 适用于测试和简单场景，数据在 JVM 内存中存储
 */
@Slf4j
public class InMemoryMemory implements Memory {
    
    /**
     * 会话存储
     * key: sessionId, value: AgentContext
     */
    private final Map<String, AgentContext> sessions = new ConcurrentHashMap<>();
    
    /**
     * 长期记忆存储
     */
    private final List<MemoryEntry> longTermMemory = Collections.synchronizedList(new ArrayList<>());
    
    /**
     * 最大长期记忆条目数
     */
    private final int maxLongTermEntries;
    
    /**
     * 默认构造函数
     */
    public InMemoryMemory() {
        this(1000);
    }
    
    /**
     * 构造函数
     * 
     * @param maxLongTermEntries 最大长期记忆条目数
     */
    public InMemoryMemory(int maxLongTermEntries) {
        this.maxLongTermEntries = maxLongTermEntries;
    }
    
    /**
     * 保存上下文到记忆
     * 将会话信息存储到内存中
     */
    @Override
    public void save(AgentContext context) {
        if (context == null || context.getSessionId() == null) {
            log.warn("Cannot save null context or context without sessionId");
            return;
        }
        
        sessions.put(context.getSessionId(), context);
        log.debug("Saved session: {}", context.getSessionId());
    }
    
    /**
     * 加载会话记忆
     */
    @Override
    public AgentContext load(String sessionId) {
        if (sessionId == null) {
            return null;
        }
        
        AgentContext context = sessions.get(sessionId);
        log.debug("Loaded session: {} (found: {})", sessionId, context != null);
        return context;
    }
    
    /**
     * 检索相关记忆
     * 简单的关键词匹配检索（实际生产环境应使用向量相似性）
     */
    @Override
    public List<MemoryEntry> retrieve(String query, int limit) {
        if (query == null || query.trim().isEmpty()) {
            return Collections.emptyList();
        }
        
        String[] keywords = query.toLowerCase().split("\\s+");
        
        return longTermMemory.stream()
            .sorted((a, b) -> {
                // 按相关性得分排序（简单实现：匹配关键词数量）
                double scoreA = calculateRelevance(a.content(), keywords);
                double scoreB = calculateRelevance(b.content(), keywords);
                return Double.compare(scoreB, scoreA); // 降序
            })
            .limit(limit)
            .map(entry -> new MemoryEntry(
                entry.id(),
                entry.content(),
                calculateRelevance(entry.content(), keywords),
                entry.metadata(),
                entry.timestamp()
            ))
            .collect(Collectors.toList());
    }
    
    /**
     * 添加文本到长期记忆
     */
    @Override
    public void remember(String content, Map<String, Object> metadata) {
        if (content == null || content.trim().isEmpty()) {
            return;
        }
        
        // 检查容量，超出则移除最旧的
        if (longTermMemory.size() >= maxLongTermEntries) {
            longTermMemory.remove(0);
        }
        
        MemoryEntry entry = new MemoryEntry(
            UUID.randomUUID().toString(),
            content,
            1.0,
            metadata != null ? metadata : new HashMap<>(),
            Instant.now()
        );
        
        longTermMemory.add(entry);
        log.debug("Added to long-term memory: {} chars", content.length());
    }
    
    /**
     * 删除会话记忆
     */
    @Override
    public void delete(String sessionId) {
        if (sessionId == null) {
            return;
        }
        
        sessions.remove(sessionId);
        log.debug("Deleted session: {}", sessionId);
    }
    
    /**
     * 清空所有记忆
     */
    @Override
    public void clear() {
        sessions.clear();
        longTermMemory.clear();
        log.info("All memory cleared");
    }
    
    /**
     * 获取记忆类型
     */
    @Override
    public String getType() {
        return "in-memory";
    }
    
    /**
     * 获取所有会话ID
     */
    public Set<String> getSessionIds() {
        return new HashSet<>(sessions.keySet());
    }
    
    /**
     * 获取会话数量
     */
    public int getSessionCount() {
        return sessions.size();
    }
    
    /**
     * 获取长期记忆条目数
     */
    public int getLongTermMemorySize() {
        return longTermMemory.size();
    }
    
    /**
     * 计算文本与关键词的相关性得分
     * 
     * @param content 文本内容
     * @param keywords 关键词数组
     * @return 相关性得分（0-1之间）
     */
    private double calculateRelevance(String content, String[] keywords) {
        if (content == null || keywords.length == 0) {
            return 0.0;
        }
        
        String lowerContent = content.toLowerCase();
        int matches = 0;
        
        for (String keyword : keywords) {
            if (lowerContent.contains(keyword)) {
                matches++;
            }
        }
        
        return (double) matches / keywords.length;
    }
}
