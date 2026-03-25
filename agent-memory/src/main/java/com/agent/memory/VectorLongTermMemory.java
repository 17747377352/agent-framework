package com.agent.memory;

import com.agent.core.AgentContext;
import com.agent.core.Memory;
import com.agent.llm.LLMProvider;
import lombok.Builder;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;

import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 向量数据库长期记忆
 * 使用向量相似度检索相关历史信息
 */
@Slf4j
public class VectorLongTermMemory implements Memory {

    private final VectorStore vectorStore;
    private final LLMProvider llmProvider;
    private final MemoryConfig config;

    @Builder
    public VectorLongTermMemory(VectorStore vectorStore, 
                                LLMProvider llmProvider,
                                MemoryConfig config) {
        this.vectorStore = vectorStore;
        this.llmProvider = llmProvider;
        this.config = config != null ? config : MemoryConfig.defaults();
    }

    @Override
    public void save(AgentContext context) {
        try {
            String content = buildDocumentContent(context);
            String docId = generateDocId(context.getSessionId(), context.getStepCount());
            
            Document document = new Document(
                    docId,
                    content,
                    buildMetadata(context)
            );
            
            vectorStore.add(List.of(document));
            
            log.debug("Saved to vector store: session={}, step={}", 
                    context.getSessionId(), context.getStepCount());
            
            if (shouldSummarize(context)) {
                summarizeAndSave(context);
            }
            
        } catch (Exception e) {
            log.error("Failed to save to vector store", e);
        }
    }

    @Override
    public AgentContext load(String sessionId) {
        // 向量存储主要用于检索，不直接加载完整上下文
        return null;
    }

    @Override
    public List<MemoryEntry> retrieve(String query, int limit) {
        try {
            SearchRequest request = SearchRequest.builder()
                    .query(query)
                    .topK(limit)
                    .similarityThreshold(config.similarityThreshold)
                    .build();
            
            List<Document> documents = vectorStore.similaritySearch(request);
            
            return documents.stream()
                    .map(this::convertToEntry)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toList());
                    
        } catch (Exception e) {
            log.error("Failed to retrieve memories: {}", query, e);
            return Collections.emptyList();
        }
    }

    @Override
    public void remember(String content, Map<String, Object> metadata) {
        try {
            String docId = "memory-" + System.currentTimeMillis();
            
            Map<String, Object> docMetadata = metadata != null ? 
                    new HashMap<>(metadata) : new HashMap<>();
            docMetadata.put("timestamp", Instant.now().toString());
            
            Document document = new Document(docId, content, docMetadata);
            vectorStore.add(List.of(document));
            
            log.debug("Saved memory to vector store: {}", docId);
        } catch (Exception e) {
            log.error("Failed to remember content", e);
        }
    }

    @Override
    public void delete(String sessionId) {
        log.warn("Vector store delete by sessionId not supported yet: {}", sessionId);
    }

    @Override
    public void clear() {
        log.warn("Vector store clear not supported");
    }

    @Override
    public String getType() {
        return "vector-long-term";
    }

    /**
     * 检索特定会话的相关记忆
     */
    public List<MemoryFragment> searchSessionMemories(String sessionId, String query, int topK) {
        List<MemoryFragment> sessionMemories = loadSessionMemories(sessionId);
        
        return sessionMemories.stream()
                .sorted((a, b) -> Double.compare(
                        calculateRelevance(b.getContent(), query),
                        calculateRelevance(a.getContent(), query)
                ))
                .limit(topK)
                .collect(Collectors.toList());
    }

    /**
     * 加载会话的所有记忆片段
     */
    public List<MemoryFragment> loadSessionMemories(String sessionId) {
        try {
            SearchRequest request = SearchRequest.builder()
                    .query(sessionId)
                    .topK(1000)
                    .build();
            
            List<Document> documents = vectorStore.similaritySearch(request);
            
            return documents.stream()
                    .filter(doc -> sessionId.equals(doc.getMetadata().get("sessionId")))
                    .map(this::convertToFragment)
                    .filter(Objects::nonNull)
                    .sorted(Comparator.comparing(MemoryFragment::getTimestamp).reversed())
                    .collect(Collectors.toList());
                    
        } catch (Exception e) {
            log.error("Failed to load session memories: {}", sessionId, e);
            return Collections.emptyList();
        }
    }

    // ============ 私有方法 ============

    private String buildDocumentContent(AgentContext context) {
        StringBuilder sb = new StringBuilder();
        
        sb.append("User: ").append(context.getInput()).append("\n\n");
        
        if (!context.getHistory().isEmpty()) {
            sb.append("Conversation:\n");
            int start = Math.max(0, context.getHistory().size() - 5);
            for (int i = start; i < context.getHistory().size(); i++) {
                AgentContext.Message msg = context.getHistory().get(i);
                sb.append(msg.getRole()).append(": ")
                  .append(msg.getContent()).append("\n");
            }
        }
        
        return sb.toString();
    }

    private Map<String, Object> buildMetadata(AgentContext context) {
        Map<String, Object> metadata = new HashMap<>();
        metadata.put("sessionId", context.getSessionId());
        metadata.put("stepCount", context.getStepCount());
        metadata.put("timestamp", Instant.now().toString());
        metadata.put("input", context.getInput());
        return metadata;
    }

    private String generateDocId(String sessionId, int stepCount) {
        return sessionId + "-" + stepCount + "-" + System.currentTimeMillis();
    }

    private boolean shouldSummarize(AgentContext context) {
        return context.getHistory().size() % config.summaryInterval == 0 &&
               context.getHistory().size() >= config.summaryInterval;
    }

    private void summarizeAndSave(AgentContext context) {
        try {
            String conversation = context.getHistoryAsText();
            String prompt = "请对以下对话生成简短摘要（100字以内）：\n\n" + conversation;
            
            String summary = llmProvider.chat(prompt);
            
            Map<String, Object> metadata = new HashMap<>();
            metadata.put("sessionId", context.getSessionId());
            metadata.put("type", "summary");
            metadata.put("timestamp", Instant.now().toString());
            
            Document summaryDoc = new Document(
                    "summary-" + context.getSessionId() + "-" + System.currentTimeMillis(),
                    "SUMMARY: " + summary,
                    metadata
            );
            
            vectorStore.add(List.of(summaryDoc));
            log.debug("Generated summary for session: {}", context.getSessionId());
            
        } catch (Exception e) {
            log.error("Failed to generate summary", e);
        }
    }

    private MemoryEntry convertToEntry(Document doc) {
        try {
            String content = doc.getText();
            Map<String, Object> metadata = doc.getMetadata();
            double score = metadata.containsKey("score") ? 
                    ((Number) metadata.get("score")).doubleValue() : 0.0;
            
            return new MemoryEntry(
                    doc.getId(),
                    content,
                    score,
                    metadata,
                    Instant.parse((String) metadata.getOrDefault("timestamp", Instant.now().toString()))
            );
        } catch (Exception e) {
            log.error("Failed to convert document to entry", e);
            return null;
        }
    }

    private MemoryFragment convertToFragment(Document doc) {
        try {
            Map<String, Object> metadata = doc.getMetadata();
            return MemoryFragment.builder()
                    .id(doc.getId())
                    .content(doc.getText())
                    .sessionId((String) metadata.get("sessionId"))
                    .timestamp(Instant.parse((String) metadata.get("timestamp")))
                    .metadata(metadata)
                    .build();
        } catch (Exception e) {
            log.error("Failed to convert document to fragment", e);
            return null;
        }
    }

    private double calculateRelevance(String content, String query) {
        String contentLower = content.toLowerCase();
        String queryLower = query.toLowerCase();
        
        String[] queryWords = queryLower.split("\\s+");
        int matchCount = 0;
        for (String word : queryWords) {
            if (contentLower.contains(word)) {
                matchCount++;
            }
        }
        
        return queryWords.length > 0 ? (double) matchCount / queryWords.length : 0;
    }

    // ============ 配置类 ============

    @Data
    @Builder
    public static class MemoryConfig {
        private double similarityThreshold;
        private int summaryInterval;
        private int maxFragmentsPerQuery;

        public static MemoryConfig defaults() {
            return MemoryConfig.builder()
                    .similarityThreshold(0.7)
                    .summaryInterval(10)
                    .maxFragmentsPerQuery(5)
                    .build();
        }
    }

    // ============ 记忆片段 ============

    @Data
    @Builder
    public static class MemoryFragment {
        private String id;
        private String content;
        private String sessionId;
        private Instant timestamp;
        private Map<String, Object> metadata;
        private double relevanceScore;
    }
}
