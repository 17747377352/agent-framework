package com.agent.examples;

import com.agent.core.Agent;
import com.agent.core.AgentConfig;
import com.agent.core.AgentContext;
import com.agent.execution.ToolRegistry;
import com.agent.llm.LLMProvider;
import com.agent.memory.InMemoryMemory;
import com.agent.reasoning.ReActReasoner;
import lombok.extern.slf4j.Slf4j;

/**
 * 数学解题 Agent
 * 
 * 使用 ReAct (Reasoning + Acting) 模式解决数学问题：
 * 1. Thought: 分析问题，决定使用哪个计算步骤
 * 2. Action: 调用计算器工具执行计算
 * 3. Observation: 获取计算结果
 * 4. 循环直到得到最终答案
 * 
 * 示例问题：
 * - "计算 (123 + 456) * 2 - 100"
 * - "一个长方形长 10 米，宽 5 米，面积是多少？"
 * - "如果 3 个苹果 12 元，5 个苹果多少钱？"
 */
@Slf4j
public class MathAgent extends Agent {
    
    /**
     * LLM 提供者
     */
    private final LLMProvider llmProvider;
    
    /**
     * 工具注册表
     */
    private final ToolRegistry toolRegistry;
    
    /**
     * ReAct 推理器
     */
    private ReActReasoner reactReasoner;
    
    /**
     * 构造函数
     * 
     * @param llmProvider LLM 提供者
     */
    public MathAgent(LLMProvider llmProvider) {
        super();
        this.llmProvider = llmProvider;
        this.toolRegistry = new ToolRegistry();
        
        // 配置 Agent
        this.config = AgentConfig.builder()
            .name("MathAgent")
            .description("解决数学问题的 Agent，使用 ReAct 推理模式")
            .systemPrompt(buildSystemPrompt())
            .maxSteps(10)
            .toolsEnabled(true)
            .reasoningEnabled(true)
            .reasoningMode("react")
            .memoryEnabled(true)
            .build();
    }
    
    /**
     * 配置 Agent
     * 注册工具和推理器
     */
    @Override
    protected void configure() {
        // 设置基类的 LLMProvider
        super.withLLM(llmProvider);
        
        // 注册计算器工具
        toolRegistry.register(new CalculatorTool());
        
        // 创建 ReAct 推理器
        this.reactReasoner = new ReActReasoner(llmProvider, toolRegistry, config.getMaxSteps());
        
        // 设置记忆
        this.memory = new InMemoryMemory();
        
        log.info("MathAgent configured with {} tools", toolRegistry.size());
    }
    
    /**
     * 核心执行循环（重写以支持 ReAct 模式）
     */
    @Override
    protected String runLoop(AgentContext context) {
        StringBuilder fullConversation = new StringBuilder();
        
        while (!context.isFinished() && !context.isMaxStepsReached()) {
            context.incrementStep();
            log.info("MathAgent step {}: {}", context.getStepCount(), context.getInput());
            
            // === Thought + Action 阶段 ===
            String response = reactReasoner.reason(context);
            fullConversation.append("Step ").append(context.getStepCount()).append("\n");
            fullConversation.append(response).append("\n\n");
            
            // 提取 Thought
            String thought = reactReasoner.extractThought(response);
            
            // 检查是否有最终答案
            String answer = reactReasoner.extractAnswer(response);
            if (answer != null) {
                log.info("MathAgent found answer: {}", answer);
                reactReasoner.addToHistory(context, thought, null, answer);
                context.setOutput(answer);  // 设置输出到上下文
                context.finish("answer_found");
                return answer;
            }
            
            // 检查是否需要执行工具
            String action = reactReasoner.extractAction(response);
            if (action != null) {
                // === Execution 阶段 ===
                ReActReasoner.ToolCall toolCall = reactReasoner.parseAction(action);
                
                if (toolCall.isValid() && toolRegistry.hasTool(toolCall.toolName())) {
                    log.info("Executing tool: {} with params: {}", 
                        toolCall.toolName(), toolCall.params());
                    
                    var tool = toolRegistry.getTool(toolCall.toolName());
                    var result = tool.execute(toolCall.params());
                    
                    // 添加到历史
                    reactReasoner.addToHistory(context, thought, action, result.getContent());
                    
                    // 将观察结果添加到上下文
                    context.addMessage("system", "Observation: " + result.getContent());
                    
                } else {
                    log.warn("Invalid tool call: {}", action);
                    reactReasoner.addToHistory(context, thought, action, 
                        "Error: Tool not found or invalid parameters");
                }
            } else {
                // 没有 Action 也没有 Answer，视为直接回答
                log.info("MathAgent direct response: {}", response);
                context.finish("direct_response");
                return response.trim();
            }
        }
        
        if (context.isMaxStepsReached()) {
            log.warn("MathAgent reached max steps");
            context.finish("max_steps");
            return "解题步骤过多，请简化问题。当前进度:\n" + fullConversation.toString();
        }
        
        return context.getOutput();
    }
    
    /**
     * 构建系统提示词
     */
    private String buildSystemPrompt() {
        return """
            你是一个数学解题助手。使用计算器工具解决数学问题。
            
            解题策略：
            1. 分析题目，确定需要的计算步骤
            2. 使用计算器工具逐步计算
            3. 每一步都说明你的思考过程
            4. 最后给出完整的答案和解释
            
            格式要求：
            Thought: 你的思考过程
            Action: calculator with {"a": 数字, "b": 数字, "operation": "操作类型"}
            
            或直接给出答案：
            Thought: 最终结论
            Answer: 答案和解释
            """;
    }
    
    /**
     * 快速创建 MathAgent
     * 
     * @param llmProvider LLM 提供者
     * @return 配置好的 MathAgent
     */
    public static MathAgent create(LLMProvider llmProvider) {
        MathAgent agent = new MathAgent(llmProvider);
        agent.initialize();
        return agent;
    }
}
