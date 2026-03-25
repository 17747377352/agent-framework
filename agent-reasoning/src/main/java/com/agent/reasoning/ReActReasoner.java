package com.agent.reasoning;

import com.agent.core.AgentContext;
import com.agent.core.Reasoner;
import com.agent.llm.LLMProvider;
import com.agent.execution.ToolRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.List;

/**
 * ReAct (Reasoning + Acting) 推理引擎
 * 
 * ReAct 是一种结合推理（Reasoning）和行动（Acting）的范式：
 * - Thought: 分析当前状态，思考下一步应该做什么
 * - Action: 根据 Thought 执行具体动作（调用工具）
 * - Observation: 观察动作执行的结果
 * 
 * 这三个步骤循环进行，直到得到最终答案。
 * 
 * 论文参考: "ReAct: Synergizing Reasoning and Acting in Language Models"
 */
@Slf4j
@RequiredArgsConstructor
public class ReActReasoner implements Reasoner {
    
    /**
     * LLM 提供者，用于生成 Thought
     */
    private final LLMProvider llmProvider;
    
    /**
     * 工具注册表，用于获取可用工具信息
     */
    private final ToolRegistry toolRegistry;
    
    /**
     * 最大迭代次数，防止无限循环
     */
    private final int maxIterations;
    
    /**
     * 默认构造函数
     */
    public ReActReasoner(LLMProvider llmProvider, ToolRegistry toolRegistry) {
        this(llmProvider, toolRegistry, 10);
    }
    
    /**
     * 执行 ReAct 推理
     * 构建包含历史 Thought-Action-Observation 的提示，让 LLM 生成下一步
     */
    @Override
    public String reason(AgentContext context) {
        log.debug("ReAct reasoning for session: {}", context.getSessionId());
        
        // 构建 ReAct 提示词
        String prompt = buildReActPrompt(context);
        
        // 调用 LLM 生成 Thought + Action
        String response = llmProvider.chat(prompt);
        
        log.debug("ReAct response: {}", response);
        return response;
    }
    
    /**
     * 构建 ReAct 提示词
     * 包含系统指令、工具描述、历史记录和当前问题
     */
    protected String buildReActPrompt(AgentContext context) {
        StringBuilder prompt = new StringBuilder();
        
        // 系统指令
        prompt.append(getPromptTemplate()).append("\n\n");
        
        // 可用工具
        if (toolRegistry != null && !toolRegistry.isEmpty()) {
            prompt.append("Available Tools:\n");
            prompt.append(toolRegistry.getToolsDescription()).append("\n");
        }
        
        // 历史 Thought-Action-Observation 循环
        List<String> reactHistory = context.getAttribute("react_history");
        if (reactHistory != null && !reactHistory.isEmpty()) {
            prompt.append("Previous Steps:\n");
            for (String step : reactHistory) {
                prompt.append(step).append("\n");
            }
            prompt.append("\n");
        }
        
        // 当前问题
        prompt.append("Question: ").append(context.getInput()).append("\n\n");
        prompt.append("Think step by step and provide your response in the format above.");
        
        return prompt.toString();
    }
    
    /**
     * 获取 ReAct 提示词模板
     * 指导 LLM 如何生成 Thought 和 Action
     */
    @Override
    public String getPromptTemplate() {
        return """
            You are an AI assistant that solves problems by thinking step by step.
            
            Follow this format:
            
            Thought: [Your reasoning about what to do next]
            Action: [Tool name] with [parameters in JSON format]
            
            Or if you have the final answer:
            
            Thought: [Your final reasoning]
            Answer: [Your final answer]
            
            Guidelines:
            1. Always start with "Thought:" to explain your reasoning
            2. If you need to use a tool, follow with "Action:"
            3. If you have the final answer, follow with "Answer:"
            4. Be concise but thorough in your reasoning
            """;
    }
    
    /**
     * 从 LLM 响应中提取 Thought
     * 
     * @param response LLM 原始响应
     * @return Thought 内容
     */
    public String extractThought(String response) {
        if (response == null) return "";
        
        String[] lines = response.split("\n");
        for (String line : lines) {
            line = line.trim();
            if (line.startsWith("Thought:")) {
                return line.substring(8).trim();
            }
        }
        return "";
    }
    
    /**
     * 从 LLM 响应中提取 Action
     * 
     * @param response LLM 原始响应
     * @return Action 内容，如果没有则返回 null
     */
    public String extractAction(String response) {
        if (response == null) return null;
        
        String[] lines = response.split("\n");
        for (String line : lines) {
            line = line.trim();
            if (line.startsWith("Action:")) {
                return line.substring(7).trim();
            }
        }
        return null;
    }
    
    /**
     * 从 LLM 响应中提取最终答案
     * 
     * @param response LLM 原始响应
     * @return Answer 内容，如果没有则返回 null
     */
    public String extractAnswer(String response) {
        if (response == null) return null;
        
        // 优先查找 "Answer:" 标记
        int answerIndex = response.indexOf("Answer:");
        if (answerIndex >= 0) {
            return response.substring(answerIndex + 7).trim();
        }
        
        // 如果没有 "Answer:" 但有 "Thought:" 没有 "Action:"，则整个响应视为答案
        if (response.contains("Thought:") && !response.contains("Action:")) {
            String thought = extractThought(response);
            if (!thought.isEmpty()) {
                return thought;
            }
        }
        
        return null;
    }
    
    /**
     * 解析 Action，提取工具名称和参数
     * 
     * @param action Action 字符串，如 "calculator with {\"a\": 1, \"b\": 2}"
     * @return 工具调用信息，解析失败返回 null
     */
    public ToolCall parseAction(String action) {
        if (action == null || action.isEmpty()) {
            return null;
        }
        
        // 格式: "toolName with {params}" 或 "toolName {params}"
        String toolName = null;
        String params = "{}";
        
        int withIndex = action.toLowerCase().indexOf(" with ");
        if (withIndex > 0) {
            toolName = action.substring(0, withIndex).trim();
            params = action.substring(withIndex + 6).trim();
        } else {
            // 尝试找 JSON 开始位置
            int jsonStart = action.indexOf('{');
            if (jsonStart > 0) {
                toolName = action.substring(0, jsonStart).trim();
                params = action.substring(jsonStart).trim();
            } else {
                toolName = action.trim();
            }
        }
        
        return new ToolCall(toolName, params);
    }
    
    /**
     * 检查响应是否包含最终答案
     * 
     * @param response LLM 响应
     * @return true 如果包含答案
     */
    public boolean hasAnswer(String response) {
        return extractAnswer(response) != null;
    }
    
    /**
     * 检查响应是否包含工具调用
     * 
     * @param response LLM 响应
     * @return true 如果包含 Action
     */
    public boolean hasAction(String response) {
        return extractAction(response) != null;
    }
    
    /**
     * 将当前步骤添加到历史记录
     * 
     * @param context Agent 上下文
     * @param thought 思考内容
     * @param action 行动内容
     * @param observation 观察结果
     */
    @SuppressWarnings("unchecked")
    public void addToHistory(AgentContext context, String thought, String action, String observation) {
        List<String> history = context.getAttribute("react_history");
        if (history == null) {
            history = new ArrayList<>();
            context.setAttribute("react_history", history);
        }
        
        StringBuilder step = new StringBuilder();
        step.append("Step ").append(context.getStepCount()).append(":\n");
        if (thought != null && !thought.isEmpty()) {
            step.append("Thought: ").append(thought).append("\n");
        }
        if (action != null && !action.isEmpty()) {
            step.append("Action: ").append(action).append("\n");
        }
        if (observation != null && !observation.isEmpty()) {
            step.append("Observation: ").append(observation).append("\n");
        }
        
        history.add(step.toString());
    }
    
    @Override
    public String getName() {
        return "react";
    }
    
    @Override
    public String getDescription() {
        return "ReAct (Reasoning + Acting) - 通过 Thought-Action-Observation 循环解决问题";
    }
    
    @Override
    public boolean requiresTools() {
        return true;
    }
    
    /**
     * 工具调用记录
     */
    public record ToolCall(String toolName, String params) {
        public boolean isValid() {
            return toolName != null && !toolName.isEmpty();
        }
    }
}
