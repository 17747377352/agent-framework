package com.agent.reasoning;

import com.agent.core.AgentContext;
import com.agent.core.Reasoner;
import com.agent.llm.LLMProvider;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.util.List;
import java.util.stream.Collectors;

/**
 * CoT (Chain-of-Thought) 思维链推理引擎
 * 
 * CoT 通过提示 LLM "一步步思考"，让模型生成中间的推理步骤，
 * 而不是直接给出答案。这显著提高了 LLM 在复杂推理任务上的表现。
 * 
 * 论文参考: "Chain-of-Thought Prompting Elicits Reasoning in Large Language Models"
 */
@Slf4j
@RequiredArgsConstructor
public class CoTReasoner implements Reasoner {
    
    /**
     * LLM 提供者
     */
    private final LLMProvider llmProvider;
    
    /**
     * 是否在答案中包含推理过程
     */
    private final boolean includeReasoning;
    
    /**
     * 默认构造函数（不包含推理过程）
     */
    public CoTReasoner(LLMProvider llmProvider) {
        this(llmProvider, false);
    }
    
    /**
     * 执行 CoT 推理
     * 构建包含历史上下文的提示，让 LLM 逐步推理
     */
    @Override
    public String reason(AgentContext context) {
        log.debug("CoT reasoning for session: {}", context.getSessionId());
        
        // 构建 CoT 提示词
        List<LLMProvider.ChatMessage> messages = buildCoTMessages(context);
        
        // 调用 LLM 进行推理
        String response = llmProvider.chat(messages);
        
        log.debug("CoT response: {}", response);
        
        // 如果不包含推理过程，提取最终答案
        if (!includeReasoning) {
            return extractFinalAnswer(response);
        }
        
        return response;
    }
    
    /**
     * 构建 CoT 消息列表
     * 包含系统提示和历史上下文
     */
    protected List<LLMProvider.ChatMessage> buildCoTMessages(AgentContext context) {
        List<LLMProvider.ChatMessage> messages = new java.util.ArrayList<>();
        
        // 系统提示
        messages.add(LLMProvider.ChatMessage.system(getPromptTemplate()));
        
        // 历史对话（转换为对话格式）
        List<AgentContext.Message> history = context.getHistory();
        if (history != null && history.size() > 1) {
            // 跳过系统消息和最后一条用户消息（会在下面添加）
            for (int i = 1; i < history.size() - 1; i++) {
                AgentContext.Message msg = history.get(i);
                messages.add(new LLMProvider.ChatMessage(msg.getRole(), msg.getContent()));
            }
        }
        
        // 当前问题
        messages.add(LLMProvider.ChatMessage.user("Question: " + context.getInput()));
        
        return messages;
    }
    
    /**
     * 获取 CoT 提示词模板
     */
    @Override
    public String getPromptTemplate() {
        return """
            You are a helpful AI assistant that solves problems step by step.
            
            When answering questions:
            1. Break down the problem into smaller steps
            2. Show your reasoning process clearly
            3. Provide the final answer
            
            Format your response as:
            Step 1: [First reasoning step]
            Step 2: [Second reasoning step]
            ...
            Final Answer: [Your final answer]
            
            Let's think step by step.
            """;
    }
    
    /**
     * 从响应中提取最终答案
     * 
     * @param response LLM 完整响应
     * @return 最终答案
     */
    public String extractFinalAnswer(String response) {
        if (response == null || response.isEmpty()) {
            return "";
        }
        
        // 查找 "Final Answer:" 标记
        String marker = "Final Answer:";
        int index = response.indexOf(marker);
        if (index >= 0) {
            return response.substring(index + marker.length()).trim();
        }
        
        // 查找其他常见标记
        String[] alternativeMarkers = {"Answer:", "Therefore,", "In conclusion,"};
        for (String alt : alternativeMarkers) {
            index = response.indexOf(alt);
            if (index >= 0) {
                return response.substring(index + alt.length()).trim();
            }
        }
        
        // 如果没有标记，返回最后一段（通常是答案）
        String[] paragraphs = response.split("\n\n");
        if (paragraphs.length > 0) {
            return paragraphs[paragraphs.length - 1].trim();
        }
        
        return response.trim();
    }
    
    /**
     * 提取推理步骤
     * 
     * @param response LLM 完整响应
     * @return 推理步骤列表
     */
    public List<String> extractReasoningSteps(String response) {
        if (response == null || response.isEmpty()) {
            return List.of();
        }
        
        return response.lines()
            .filter(line -> line.trim().startsWith("Step"))
            .map(line -> {
                // 去掉 "Step X:" 前缀
                int colonIndex = line.indexOf(':');
                if (colonIndex > 0) {
                    return line.substring(colonIndex + 1).trim();
                }
                return line.trim();
            })
            .collect(Collectors.toList());
    }
    
    @Override
    public String getName() {
        return "cot";
    }
    
    @Override
    public String getDescription() {
        return "Chain-of-Thought - 通过逐步思考解决复杂问题";
    }
    
    @Override
    public boolean requiresTools() {
        return false;
    }
}
