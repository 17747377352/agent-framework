package com.agent.examples.controller;

import com.agent.core.Agent;
import com.agent.core.AgentConfig;
import com.agent.core.AgentContext;
import com.agent.core.AgentEvent;
import com.agent.examples.MathAgent;
import com.agent.examples.dto.*;
import com.agent.execution.Tool;
import com.agent.execution.ToolRegistry;
import com.agent.llm.LLMProvider;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Agent REST API 控制器
 */
@Slf4j
@RestController
@RequestMapping("/api/agent")
@RequiredArgsConstructor
@CrossOrigin(origins = "*")
public class AgentController {

    private final LLMProvider llmProvider;
    private final ExecutorService executor = Executors.newCachedThreadPool();
    
    /**
     * 会话存储（内存存储，生产环境建议使用 Redis）
     */
    private final Map<String, List<ChatResponse>> sessionStore = new ConcurrentHashMap<>();
    private final Map<String, SessionInfo> sessionInfoStore = new ConcurrentHashMap<>();

    /**
     * 发送消息（非流式）
     */
    @PostMapping("/chat")
    public ResponseEntity<ChatResponse> chat(@RequestBody ChatRequest request) {
        String sessionId = request.getSessionId() != null ? request.getSessionId() : generateSessionId();
        
        try {
            // 创建或获取会话
            initSession(sessionId, request.getMessage());
            
            // 保存用户消息
            ChatResponse userMessage = ChatResponse.message(sessionId, request.getMessage(), "user");
            saveMessage(sessionId, userMessage);
            
            // 创建 Agent 并执行
            MathAgent agent = createAgent(request);
            String result = agent.execute(sessionId, request.getMessage());
            
            // 保存 Agent 响应
            ChatResponse agentMessage = ChatResponse.message(sessionId, result, "agent");
            saveMessage(sessionId, agentMessage);
            
            return ResponseEntity.ok(agentMessage);
            
        } catch (Exception e) {
            log.error("Chat error", e);
            return ResponseEntity.ok(ChatResponse.error(sessionId, e.getMessage()));
        }
    }

    /**
     * 发送消息（流式 - SSE）
     */
    @PostMapping(value = "/chat/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter chatStream(@RequestBody ChatRequest request) {
        String sessionId = request.getSessionId() != null ? request.getSessionId() : generateSessionId();
        SseEmitter emitter = new SseEmitter(300_000L); // 5 分钟超时
        
        executor.execute(() -> {
            try {
                // 初始化会话
                initSession(sessionId, request.getMessage());
                
                // 发送用户消息确认
                emitter.send(ChatResponse.message(sessionId, request.getMessage(), "user"));
                
                // 创建 Agent
                MathAgent agent = createAgent(request);
                
                // 添加事件监听
                StringBuilder fullResponse = new StringBuilder();
                agent.onEvent(event -> {
                    try {
                        handleAgentEvent(emitter, sessionId, event, fullResponse);
                    } catch (IOException e) {
                        log.error("Send SSE error", e);
                        emitter.completeWithError(e);
                    }
                });
                
                // 执行 Agent
                String result = agent.execute(sessionId, request.getMessage());
                
                // 发送最终结果（确保结果被发送）
                if (result != null && !result.isEmpty()) {
                    emitter.send(ChatResponse.message(sessionId, result, "agent"));
                }
                
                // 发送完成事件
                emitter.send(ChatResponse.complete(sessionId));
                emitter.complete();
                
                // 保存完整响应
                if (fullResponse.length() > 0) {
                    saveMessage(sessionId, ChatResponse.message(sessionId, fullResponse.toString(), "agent"));
                }
                
            } catch (Exception e) {
                log.error("Stream error", e);
                try {
                    emitter.send(ChatResponse.error(sessionId, e.getMessage()));
                } catch (IOException ex) {
                    log.error("Send error event failed", ex);
                }
                emitter.completeWithError(e);
            }
        });
        
        return emitter;
    }

    /**
     * 获取会话列表
     */
    @GetMapping("/sessions")
    public ResponseEntity<List<SessionInfo>> getSessions() {
        List<SessionInfo> sessions = new ArrayList<>(sessionInfoStore.values());
        sessions.sort(Comparator.comparing(SessionInfo::getUpdatedAt).reversed());
        return ResponseEntity.ok(sessions);
    }

    /**
     * 获取会话历史
     */
    @GetMapping("/sessions/{sessionId}/history")
    public ResponseEntity<List<ChatResponse>> getSessionHistory(@PathVariable String sessionId) {
        List<ChatResponse> history = sessionStore.getOrDefault(sessionId, Collections.emptyList());
        return ResponseEntity.ok(history);
    }

    /**
     * 删除会话
     */
    @DeleteMapping("/sessions/{sessionId}")
    public ResponseEntity<Void> deleteSession(@PathVariable String sessionId) {
        sessionStore.remove(sessionId);
        sessionInfoStore.remove(sessionId);
        return ResponseEntity.ok().build();
    }

    /**
     * 获取当前配置
     */
    @GetMapping("/config")
    public ResponseEntity<AgentConfigDTO> getConfig() {
        AgentConfig config = AgentConfig.defaults();
        AgentConfigDTO dto = new AgentConfigDTO();
        dto.setName(config.getName());
        dto.setDescription(config.getDescription());
        dto.setSystemPrompt(config.getSystemPrompt());
        dto.setMaxSteps(config.getMaxSteps());
        dto.setTemperature(config.getTemperature());
        dto.setMaxTokens(config.getMaxTokens());
        dto.setMemoryEnabled(config.isMemoryEnabled());
        dto.setToolsEnabled(config.isToolsEnabled());
        dto.setReasoningEnabled(config.isReasoningEnabled());
        dto.setReasoningMode(config.getReasoningMode());
        dto.setModel("qwen-turbo");
        return ResponseEntity.ok(dto);
    }

    /**
     * 获取可用工具列表
     */
    @GetMapping("/tools")
    public ResponseEntity<List<ToolInfo>> getTools() {
        // 创建临时 Agent 获取工具列表
        MathAgent tempAgent = MathAgent.create(llmProvider);
        ToolRegistry registry = tempAgent.getToolRegistry();
        
        List<ToolInfo> tools = new ArrayList<>();
        for (Tool<?> tool : registry.getAllTools()) {
            tools.add(ToolInfo.builder()
                    .name(tool.getName())
                    .description(tool.getDescription())
                    .parametersSchema(tool.getParametersSchema())
                    .category(tool.getCategory())
                    .build());
        }
        
        return ResponseEntity.ok(tools);
    }

    // ============ 私有方法 ============

    private String generateSessionId() {
        return "session-" + System.currentTimeMillis();
    }

    private void initSession(String sessionId, String firstMessage) {
        if (!sessionStore.containsKey(sessionId)) {
            sessionStore.put(sessionId, new ArrayList<>());
            
            // 生成标题（取前 20 个字符）
            String title = firstMessage.length() > 20 
                    ? firstMessage.substring(0, 20) + "..." 
                    : firstMessage;
            
            SessionInfo info = SessionInfo.builder()
                    .sessionId(sessionId)
                    .title(title)
                    .messageCount(0)
                    .createdAt(Instant.now())
                    .updatedAt(Instant.now())
                    .build();
            sessionInfoStore.put(sessionId, info);
        }
    }

    private void saveMessage(String sessionId, ChatResponse message) {
        sessionStore.computeIfAbsent(sessionId, k -> new ArrayList<>()).add(message);
        
        SessionInfo info = sessionInfoStore.get(sessionId);
        if (info != null) {
            info.setMessageCount(sessionStore.get(sessionId).size());
            info.setUpdatedAt(Instant.now());
        }
    }

    private MathAgent createAgent(ChatRequest request) {
        MathAgent agent = MathAgent.create(llmProvider);
        
        // 应用配置覆盖
        if (request.getConfigOverrides() != null) {
            // TODO: 应用配置覆盖
            log.debug("Applying config overrides: {}", request.getConfigOverrides());
        }
        
        return agent;
    }

    private void handleAgentEvent(SseEmitter emitter, String sessionId, AgentEvent event, 
                                   StringBuilder fullResponse) throws IOException {
        switch (event.getType()) {
            case START:
                log.debug("Agent started: {}", sessionId);
                break;
                
            case REASONING:
                // 可以在这里发送思考中的状态
                break;
                
            case EXECUTION:
                // 工具执行中
                if (event.getContext() != null && event.getContext().getLastToolExecution() != null) {
                    var toolExec = event.getContext().getLastToolExecution();
                    ChatResponse.ReActStepInfo stepInfo = ChatResponse.ReActStepInfo.builder()
                            .stepNumber(event.getContext().getStepCount())
                            .stepType("action")
                            .toolName(toolExec.getToolName())
                            .toolParams(toolExec.getParams())
                            .status("running")
                            .build();
                    emitter.send(ChatResponse.step(sessionId, stepInfo));
                }
                break;
                
            case FEEDBACK:
                // 获取观察结果
                if (event.getContext() != null && event.getContext().getLastToolExecution() != null) {
                    var toolExec = event.getContext().getLastToolExecution();
                    ChatResponse.ReActStepInfo stepInfo = ChatResponse.ReActStepInfo.builder()
                            .stepNumber(event.getContext().getStepCount())
                            .stepType("observation")
                            .observation(toolExec.getResult().getContent())
                            .status("completed")
                            .build();
                    emitter.send(ChatResponse.step(sessionId, stepInfo));
                }
                break;
                
            case COMPLETE:
                // 执行完成，已在执行后显式发送结果
                String output = event.getContext() != null ? event.getContext().getOutput() : null;
                if (output != null && !output.isEmpty()) {
                    fullResponse.append(output);
                }
                break;
                
            case ERROR:
                String errorMsg = event.getError() != null ? event.getError().getMessage() : "Unknown error";
                emitter.send(ChatResponse.error(sessionId, errorMsg));
                break;
                
            default:
                break;
        }
    }
}
