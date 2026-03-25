package com.agent.reasoning;

import com.agent.core.AgentContext;
import com.agent.core.Reasoner;
import com.agent.llm.LLMProvider;
import com.agent.execution.ToolRegistry;
import lombok.Builder;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.List;

/**
 * Reflection（反思）推理引擎
 * 
 * 核心思想：
 * 1. 生成初始回答（Draft）
 * 2. 自我反思（Reflect）- 评估回答的正确性、完整性
 * 3. 如有问题，重新推理并修正（Refine）
 * 4. 返回最终答案
 * 
 * 论文参考："Self-Refine: Iterative Refinement with Self-Feedback"
 */
@Slf4j
public class ReflectionReasoner implements Reasoner {

    private final LLMProvider llmProvider;
    private final ToolRegistry toolRegistry;
    private final ReflectionConfig config;
    private final ReActReasoner reactReasoner;

    public ReflectionReasoner(LLMProvider llmProvider, ToolRegistry toolRegistry) {
        this(llmProvider, toolRegistry, ReflectionConfig.defaults());
    }

    public ReflectionReasoner(LLMProvider llmProvider, ToolRegistry toolRegistry, ReflectionConfig config) {
        this.llmProvider = llmProvider;
        this.toolRegistry = toolRegistry;
        this.config = config;
        this.reactReasoner = new ReActReasoner(llmProvider, toolRegistry, config.maxIterations());
    }

    @Override
    public String reason(AgentContext context) {
        log.info("Starting reflection reasoning for session: {}", context.getSessionId());
        
        List<ReflectionIteration> iterations = new ArrayList<>();
        String currentAnswer = null;
        
        for (int iteration = 0; iteration < config.maxReflections(); iteration++) {
            log.debug("Reflection iteration {}/{}", iteration + 1, config.maxReflections());
            
            // 第一步：生成回答（使用 ReAct 或直接生成）
            if (currentAnswer == null) {
                currentAnswer = generateInitialAnswer(context);
            }
            
            // 第二步：自我反思
            ReflectionResult reflection = reflect(context, currentAnswer, iteration);
            
            // 记录迭代
            iterations.add(new ReflectionIteration(
                    iteration,
                    currentAnswer,
                    reflection.critique(),
                    reflection.isCorrect(),
                    reflection.score()
            ));
            
            // 如果回答正确或达到最大迭代次数，结束
            if (reflection.isCorrect() || iteration == config.maxReflections() - 1) {
                log.info("Reflection completed after {} iterations, final score: {}", 
                        iteration + 1, reflection.score());
                break;
            }
            
            // 第三步：修正回答
            currentAnswer = refine(context, currentAnswer, reflection.critique());
        }
        
        // 保存反思历史到上下文
        context.setAttribute("reflection_iterations", iterations);
        context.setAttribute("reflection_count", iterations.size());
        
        return currentAnswer;
    }

    /**
     * 生成初始回答
     */
    private String generateInitialAnswer(AgentContext context) {
        if (config.useReAct()) {
            // 使用 ReAct 生成初始回答
            return reactReasoner.reason(context);
        } else {
            // 直接生成回答
            String prompt = buildGenerationPrompt(context);
            return llmProvider.chat(prompt);
        }
    }

    /**
     * 自我反思
     */
    private ReflectionResult reflect(AgentContext context, String answer, int iteration) {
        String prompt = buildReflectionPrompt(context, answer, iteration);
        String reflection = llmProvider.chat(prompt);
        
        // 解析反思结果
        return parseReflection(reflection);
    }

    /**
     * 修正回答
     */
    private String refine(AgentContext context, String answer, String critique) {
        String prompt = buildRefinementPrompt(context, answer, critique);
        return llmProvider.chat(prompt);
    }

    /**
     * 构建生成提示词
     */
    private String buildGenerationPrompt(AgentContext context) {
        StringBuilder prompt = new StringBuilder();
        prompt.append("You are a helpful AI assistant. Please answer the following question.\n\n");
        prompt.append("Question: ").append(context.getInput()).append("\n\n");
        
        if (toolRegistry != null && !toolRegistry.isEmpty()) {
            prompt.append("Available tools:\n");
            prompt.append(toolRegistry.getToolsDescription()).append("\n\n");
            prompt.append("You can use these tools to help answer the question.\n\n");
        }
        
        prompt.append("Please provide a detailed and accurate answer.");
        return prompt.toString();
    }

    /**
     * 构建反思提示词
     */
    private String buildReflectionPrompt(AgentContext context, String answer, int iteration) {
        StringBuilder prompt = new StringBuilder();
        prompt.append("You are an expert reviewer. Please critically evaluate the following answer.\n\n");
        prompt.append("Original Question: ").append(context.getInput()).append("\n\n");
        prompt.append("Proposed Answer:\n").append(answer).append("\n\n");
        
        if (iteration > 0) {
            prompt.append("This is revision ").append(iteration + 1).append(". ");
            prompt.append("Please be extra critical to ensure quality.\n\n");
        }
        
        prompt.append("""
            Please evaluate the answer and provide feedback in the following format:
            
            Correct: [YES/NO] - Is the answer factually correct?
            Complete: [YES/NO] - Does it fully address the question?
            Score: [0-10] - Overall quality score
            Issues: [List any errors, omissions, or areas for improvement]
            Suggestions: [How to improve the answer]
            
            If the answer is correct and complete (Score >= 8), respond with:
            Correct: YES
            Complete: YES
            Score: [score]
            Issues: None
            Suggestions: None
            """);
        
        return prompt.toString();
    }

    /**
     * 构建修正提示词
     */
    private String buildRefinementPrompt(AgentContext context, String answer, String critique) {
        StringBuilder prompt = new StringBuilder();
        prompt.append("You are a helpful AI assistant. Please improve your previous answer based on the feedback.\n\n");
        prompt.append("Original Question: ").append(context.getInput()).append("\n\n");
        prompt.append("Your Previous Answer:\n").append(answer).append("\n\n");
        prompt.append("Feedback for Improvement:\n").append(critique).append("\n\n");
        prompt.append("Please provide an improved answer that addresses all the issues mentioned in the feedback.");
        return prompt.toString();
    }

    /**
     * 解析反思结果
     */
    private ReflectionResult parseReflection(String reflection) {
        boolean isCorrect = false;
        boolean isComplete = false;
        double score = 5.0;
        StringBuilder critique = new StringBuilder();
        
        String[] lines = reflection.split("\n");
        for (String line : lines) {
            line = line.trim();
            
            if (line.startsWith("Correct:")) {
                isCorrect = line.toLowerCase().contains("yes");
            } else if (line.startsWith("Complete:")) {
                isComplete = line.toLowerCase().contains("yes");
            } else if (line.startsWith("Score:")) {
                try {
                    String scoreStr = line.replaceAll(".*\\b(\\d+(\\.\\d+)?)\\b.*", "$1");
                    score = Double.parseDouble(scoreStr);
                } catch (NumberFormatException e) {
                    log.warn("Failed to parse score from: {}", line);
                }
            } else if (line.startsWith("Issues:") || line.startsWith("Suggestions:")) {
                critique.append(line).append("\n");
            } else if (!line.isEmpty() && !line.startsWith("[") && critique.length() > 0) {
                critique.append(line).append("\n");
            }
        }
        
        return new ReflectionResult(
                isCorrect && isComplete,
                critique.toString().trim(),
                score
        );
    }

    @Override
    public String getName() {
        return "reflection";
    }

    @Override
    public String getDescription() {
        return "Reflection - 通过自我反思和迭代修正生成高质量回答";
    }

    @Override
    public boolean requiresTools() {
        return config.useReAct();
    }

    @Override
    public String getPromptTemplate() {
        return """
            You are using Reflection reasoning mode.
            
            This mode works in three steps:
            1. Generate an initial answer
            2. Reflect on the answer's correctness and completeness
            3. Refine the answer based on self-feedback
            
            The process repeats until the answer is satisfactory or max iterations reached.
            """;
    }

    // ============ 数据类 ============

    @Builder
    public record ReflectionConfig(
            int maxReflections,      // 最大反思次数
            int maxIterations,       // ReAct 最大迭代次数
            boolean useReAct,        // 是否使用 ReAct 生成初始答案
            double scoreThreshold    // 认为正确的分数阈值
    ) {
        public static ReflectionConfig defaults() {
            return ReflectionConfig.builder()
                    .maxReflections(3)
                    .maxIterations(10)
                    .useReAct(true)
                    .scoreThreshold(8.0)
                    .build();
        }
    }

    public record ReflectionResult(boolean isCorrect, String critique, double score) {}
    
    public record ReflectionIteration(
            int iteration,
            String answer,
            String critique,
            boolean isCorrect,
            double score
    ) {}
}
