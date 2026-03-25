package com.agent.core;

import com.agent.execution.Tool;
import com.agent.execution.ToolRegistry;
import com.agent.llm.LLMProvider;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Agent 抽象基类
 * 提供 Agent 生命周期管理和核心执行循环
 */
@Slf4j
public abstract class Agent {
    
    @Getter
    protected String agentId;
    
    @Getter
    protected AgentConfig config;
    
    protected LLMProvider llmProvider;
    protected Memory memory;
    protected Reasoner reasoner;
    protected Planner planner;
    protected DecisionEngine decisionEngine;
    protected ToolRegistry toolRegistry;
    
    protected List<Consumer<AgentEvent>> eventListeners = new ArrayList<>();
    
    /**
     * 构造函数
     */
    public Agent() {
        this.agentId = generateAgentId();
        this.config = AgentConfig.defaults();
        this.toolRegistry = new ToolRegistry();
    }
    
    /**
     * 生成 Agent ID
     */
    protected String generateAgentId() {
        return this.getClass().getSimpleName() + "-" + UUID.randomUUID().toString().substring(0, 8);
    }
    
    /**
     * 配置 Agent（子类重写）
     */
    protected abstract void configure();
    
    /**
     * 初始化 Agent
     */
    public void initialize() {
        log.info("Initializing Agent: {}", agentId);
        configure();
        
        if (llmProvider == null) {
            throw new IllegalStateException("LLMProvider must be configured");
        }
        
        log.info("Agent {} initialized with config: {}", agentId, config);
    }
    
    /**
     * 执行 Agent（同步）
     */
    public String execute(String input) {
        AgentContext context = AgentContext.create(null);
        context.setInput(input);
        context.setRawInput(input);
        context.setConfig(config);
        context.setMemory(memory);
        
        return execute(context);
    }
    
    /**
     * 执行 Agent（带会话ID）
     */
    public String execute(String sessionId, String input) {
        AgentContext context = AgentContext.create(sessionId);
        context.setInput(input);
        context.setRawInput(input);
        context.setConfig(config);
        context.setMemory(memory);
        
        return execute(context);
    }
    
    /**
     * 执行 Agent（使用已有上下文）
     */
    public String execute(AgentContext context) {
        emitEvent(AgentEvent.start(context));
        
        try {
            // 添加系统提示
            context.addMessage("system", config.getSystemPrompt());
            context.addMessage("user", context.getInput());
            
            // 核心执行循环
            String result = runLoop(context);
            
            emitEvent(AgentEvent.complete(context, result));
            return result;
            
        } catch (Exception e) {
            log.error("Agent execution failed", e);
            emitEvent(AgentEvent.error(context, e));
            throw new AgentExecutionException("Agent execution failed", e);
        }
    }
    
    /**
     * 异步执行
     */
    public Mono<String> executeAsync(String input) {
        return Mono.fromCallable(() -> execute(input))
            .subscribeOn(Schedulers.boundedElastic());
    }
    
    /**
     * 流式执行
     */
    public Flux<String> executeStream(String input) {
        // 默认实现：完整执行后返回
        return Flux.defer(() -> Flux.just(execute(input)));
    }
    
    /**
     * 核心执行循环（可被重写）
     */
    protected String runLoop(AgentContext context) {
        while (!context.isFinished() && !context.isMaxStepsReached()) {
            context.incrementStep();
            log.debug("Agent step {}: {}", context.getStepCount(), context.getInput());
            
            // 感知阶段
            perceive(context);
            
            // 推理阶段
            String thought = reason(context);
            
            // 决策阶段
            Decision decision = decide(context, thought);
            
            // 执行阶段
            String observation = act(context, decision);
            
            // 反馈阶段
            feedback(context, observation);
            
            // 检查是否完成
            if (shouldFinish(context, observation)) {
                context.finish("completed");
                return observation;
            }
        }
        
        if (context.isMaxStepsReached()) {
            context.finish("max_steps_reached");
            return "执行步骤超过最大值，请简化问题或调整配置";
        }
        
        return context.getOutput();
    }
    
    /**
     * 感知阶段
     */
    protected void perceive(AgentContext context) {
        emitEvent(AgentEvent.perception(context));
        // 子类可扩展
    }
    
    /**
     * 推理阶段
     */
    protected String reason(AgentContext context) {
        emitEvent(AgentEvent.reasoning(context));
        
        if (!config.isReasoningEnabled() || reasoner == null) {
            return context.getInput();
        }
        
        return reasoner.reason(context);
    }
    
    /**
     * 决策阶段
     */
    protected Decision decide(AgentContext context, String thought) {
        emitEvent(AgentEvent.decision(context));
        
        if (decisionEngine != null) {
            return decisionEngine.decide(context, thought);
        }
        
        // 默认决策：直接返回 thought 作为输出
        return Decision.answer(thought);
    }
    
    /**
     * 执行阶段
     */
    protected String act(AgentContext context, Decision decision) {
        emitEvent(AgentEvent.execution(context));
        
        if (decision.isUseTool() && toolRegistry != null) {
            var tool = toolRegistry.getTool(decision.getToolName());
            if (tool != null) {
                var result = tool.execute(decision.getToolParams());
                context.addToolExecution(decision.getToolName(), decision.getToolParams(), result);
                return result.getContent();
            }
        }
        
        return decision.getContent();
    }
    
    /**
     * 反馈阶段
     */
    protected void feedback(AgentContext context, String observation) {
        emitEvent(AgentEvent.feedback(context));
        
        // 更新上下文
        context.addMessage("assistant", observation);
        context.setOutput(observation);
        
        // 保存到记忆
        if (memory != null && config.isMemoryEnabled()) {
            memory.save(context);
        }
    }
    
    /**
     * 检查是否应该结束
     */
    protected boolean shouldFinish(AgentContext context, String output) {
        // 默认：单步执行
        return context.getStepCount() >= 1 && !config.isToolsEnabled();
    }
    
    /**
     * 添加事件监听
     */
    public void onEvent(Consumer<AgentEvent> listener) {
        eventListeners.add(listener);
    }
    
    /**
     * 发送事件
     */
    protected void emitEvent(AgentEvent event) {
        eventListeners.forEach(listener -> {
            try {
                listener.accept(event);
            } catch (Exception e) {
                log.warn("Event listener failed", e);
            }
        });
    }
    
    // ============ Builder 方法 ============
    
    public Agent withConfig(AgentConfig config) {
        this.config = config;
        return this;
    }
    
    public Agent withLLM(LLMProvider llmProvider) {
        this.llmProvider = llmProvider;
        return this;
    }
    
    public Agent withMemory(Memory memory) {
        this.memory = memory;
        return this;
    }
    
    public Agent withReasoner(Reasoner reasoner) {
        this.reasoner = reasoner;
        return this;
    }
    
    public Agent withPlanner(Planner planner) {
        this.planner = planner;
        return this;
    }
    
    public Agent withDecisionEngine(DecisionEngine decisionEngine) {
        this.decisionEngine = decisionEngine;
        return this;
    }
    
    public Agent withTool(Tool tool) {
        this.toolRegistry.register(tool);
        return this;
    }
    
    public Agent withTools(List<Tool> tools) {
        tools.forEach(this::withTool);
        return this;
    }
    
    /**
     * 获取工具注册表
     */
    public ToolRegistry getToolRegistry() {
        return toolRegistry;
    }
    
    /**
     * 决策结果
     */
    @Getter
    public static class Decision {
        private final boolean useTool;
        private final String toolName;
        private final String toolParams;
        private final String content;
        
        private Decision(boolean useTool, String toolName, String toolParams, String content) {
            this.useTool = useTool;
            this.toolName = toolName;
            this.toolParams = toolParams;
            this.content = content;
        }
        
        public static Decision answer(String content) {
            return new Decision(false, null, null, content);
        }
        
        public static Decision tool(String toolName, String params) {
            return new Decision(true, toolName, params, null);
        }
    }
    
    /**
     * Agent 执行异常
     */
    public static class AgentExecutionException extends RuntimeException {
        public AgentExecutionException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
