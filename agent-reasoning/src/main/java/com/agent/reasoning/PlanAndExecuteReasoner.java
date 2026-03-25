package com.agent.reasoning;

import com.agent.core.AgentContext;
import com.agent.core.Reasoner;
import com.agent.llm.LLMProvider;
import com.agent.execution.Tool;
import com.agent.execution.ToolRegistry;
import com.agent.execution.ToolResult;
import lombok.Builder;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Plan-and-Execute（规划-执行）推理引擎
 * 
 * 核心思想：
 * 1. 规划阶段（Plan）：将复杂任务分解为有序的步骤列表
 * 2. 执行阶段（Execute）：按顺序执行每个步骤
 * 3. 重规划（Replan）：根据执行结果判断是否需要调整计划
 * 
 * 特点：
 * - 适用于需要多步骤协作的复杂任务
 * - 可提前看到完整执行计划
 * - 支持动态调整计划
 * 
 * 论文参考："Plan-and-Solve Prompting: Improving Zero-Shot Chain-of-Thought Reasoning"
 */
@Slf4j
public class PlanAndExecuteReasoner implements Reasoner {

    private final LLMProvider llmProvider;
    private final ToolRegistry toolRegistry;
    private final PlanConfig config;

    public PlanAndExecuteReasoner(LLMProvider llmProvider, ToolRegistry toolRegistry) {
        this(llmProvider, toolRegistry, PlanConfig.defaults());
    }

    public PlanAndExecuteReasoner(LLMProvider llmProvider, ToolRegistry toolRegistry, PlanConfig config) {
        this.llmProvider = llmProvider;
        this.toolRegistry = toolRegistry;
        this.config = config;
    }

    @Override
    public String reason(AgentContext context) {
        log.info("Starting Plan-and-Execute reasoning for: {}", context.getInput());
        
        // 第一阶段：生成初始计划
        Plan plan = createPlan(context);
        context.setAttribute("current_plan", plan);
        log.info("Created plan with {} steps", plan.getSteps().size());
        
        List<ExecutionResult> executionHistory = new ArrayList<>();
        int replanCount = 0;
        
        // 执行计划
        for (int i = 0; i < plan.getSteps().size(); i++) {
            PlanStep step = plan.getSteps().get(i);
            
            log.debug("Executing step {}/{}: {}", i + 1, plan.getSteps().size(), step.getDescription());
            
            // 执行步骤
            ExecutionResult result = executeStep(context, step, executionHistory);
            executionHistory.add(result);
            
            // 检查是否需要重规划
            if (result.isSuccess()) {
                step.setStatus(StepStatus.COMPLETED);
                step.setResult(result.getOutput());
            } else {
                step.setStatus(StepStatus.FAILED);
                step.setError(result.getError());
                
                // 判断是否需要重规划
                if (shouldReplan(plan, result, replanCount)) {
                    log.info("Replanning after step {} failure", i + 1);
                    plan = replan(context, plan, executionHistory, i);
                    replanCount++;
                    context.setAttribute("current_plan", plan);
                    
                    // 从重规划点继续
                    i = findReplanStepIndex(plan, i) - 1;
                    continue;
                } else {
                    // 重规划次数用尽，返回错误
                    return formatErrorResult(plan, executionHistory);
                }
            }
            
            // 检查是否有动态添加的步骤
            if (result.getNewSteps() != null && !result.getNewSteps().isEmpty()) {
                log.info("Adding {} new steps from execution result", result.getNewSteps().size());
                plan.getSteps().addAll(i + 1, result.getNewSteps());
            }
        }
        
        // 生成最终答案
        String finalAnswer = synthesizeResult(context, plan, executionHistory);
        
        // 保存执行历史
        context.setAttribute("plan_execution_history", executionHistory);
        context.setAttribute("replan_count", replanCount);
        
        return finalAnswer;
    }

    /**
     * 创建初始计划
     */
    public Plan createPlan(AgentContext context) {
        String prompt = buildPlanningPrompt(context);
        String response = llmProvider.chat(prompt);
        
        return parsePlan(response);
    }

    /**
     * 执行单个步骤
     */
    public ExecutionResult executeStep(AgentContext context, PlanStep step, 
                                       List<ExecutionResult> history) {
        try {
            String prompt = buildExecutionPrompt(context, step, history);
            
            // 检查是否需要调用工具
            if (step.getToolName() != null && toolRegistry != null) {
                Tool<?> tool = toolRegistry.getTool(step.getToolName());
                if (tool != null) {
                    String params = step.getToolParams() != null ? 
                            step.getToolParams() : "{}";
                    ToolResult result = tool.execute(params);
                    
                    return ExecutionResult.builder()
                            .stepIndex(step.getIndex())
                            .output(result.getContent())
                            .success(result.isSuccess())
                            .error(result.getError())
                            .build();
                }
            }
            
            // 使用 LLM 执行步骤
            String result = llmProvider.chat(prompt);
            
            return ExecutionResult.builder()
                    .stepIndex(step.getIndex())
                    .output(result)
                    .success(true)
                    .build();
                    
        } catch (Exception e) {
            log.error("Step execution failed: {}", step.getDescription(), e);
            return ExecutionResult.builder()
                    .stepIndex(step.getIndex())
                    .success(false)
                    .error(e.getMessage())
                    .build();
        }
    }

    /**
     * 判断是否需要重规划
     */
    public boolean shouldReplan(Plan plan, ExecutionResult result, int replanCount) {
        if (replanCount >= config.maxReplans()) {
            return false;
        }
        
        // 步骤失败时考虑重规划
        if (!result.isSuccess()) {
            return true;
        }
        
        // 检查结果是否满足预期
        if (result.getOutput() != null && result.getOutput().contains("REPLAN:")) {
            return true;
        }
        
        return false;
    }

    /**
     * 重规划
     */
    public Plan replan(AgentContext context, Plan currentPlan, 
                       List<ExecutionResult> history, int failedStepIndex) {
        String prompt = buildReplanningPrompt(context, currentPlan, history, failedStepIndex);
        String response = llmProvider.chat(prompt);
        
        Plan newPlan = parsePlan(response);
        newPlan.setReplanFromStep(failedStepIndex);
        newPlan.setReplanCount(currentPlan.getReplanCount() + 1);
        
        return newPlan;
    }

    /**
     * 合成最终结果
     */
    public String synthesizeResult(AgentContext context, Plan plan, 
                                   List<ExecutionResult> history) {
        StringBuilder result = new StringBuilder();
        
        if (config.includePlanInOutput()) {
            result.append("执行计划:\n");
            for (PlanStep step : plan.getSteps()) {
                result.append("  ").append(step.getIndex() + 1).append(". ")
                      .append(step.getDescription());
                if (step.getStatus() == StepStatus.COMPLETED) {
                    result.append(" ✓");
                }
                result.append("\n");
            }
            result.append("\n");
        }
        
        // 收集所有执行结果
        StringBuilder executionDetails = new StringBuilder();
        for (ExecutionResult exec : history) {
            if (exec.getOutput() != null) {
                executionDetails.append(exec.getOutput()).append("\n");
            }
        }
        
        // 使用 LLM 生成最终答案
        String synthesisPrompt = buildSynthesisPrompt(context, executionDetails.toString());
        String finalAnswer = llmProvider.chat(synthesisPrompt);
        
        result.append(finalAnswer);
        return result.toString();
    }

    // ============ 提示词构建 ============

    private String buildPlanningPrompt(AgentContext context) {
        StringBuilder prompt = new StringBuilder();
        prompt.append("You are a task planner. Please break down the following task into steps.\n\n");
        prompt.append("Task: ").append(context.getInput()).append("\n\n");
        
        if (toolRegistry != null && !toolRegistry.isEmpty()) {
            prompt.append("Available tools:\n");
            for (var tool : toolRegistry.getAllTools()) {
                prompt.append("- ").append(tool.getName())
                      .append(": ").append(tool.getDescription()).append("\n");
            }
            prompt.append("\n");
        }
        
        prompt.append("""
            Please create a step-by-step plan to accomplish this task.
            
            Format your response as:
            PLAN:
            1. [Step description] (Tool: tool_name if needed)
            2. [Step description]
            ...
            
            For each step:
            - Make it specific and actionable
            - Indicate which tool to use if applicable
            - Ensure steps are in logical order
            """);
        
        return prompt.toString();
    }

    private String buildExecutionPrompt(AgentContext context, PlanStep step, 
                                        List<ExecutionResult> history) {
        StringBuilder prompt = new StringBuilder();
        prompt.append("Execute the following step:\n\n");
        prompt.append("Original Task: ").append(context.getInput()).append("\n\n");
        
        if (!history.isEmpty()) {
            prompt.append("Previous Results:\n");
            for (ExecutionResult result : history) {
                prompt.append("Step ").append(result.getStepIndex() + 1)
                      .append(": ").append(result.getOutput()).append("\n");
            }
            prompt.append("\n");
        }
        
        prompt.append("Current Step: ").append(step.getDescription()).append("\n\n");
        prompt.append("Please execute this step and provide the result.");
        
        return prompt.toString();
    }

    private String buildReplanningPrompt(AgentContext context, Plan plan, 
                                         List<ExecutionResult> history, int failedStepIndex) {
        StringBuilder prompt = new StringBuilder();
        prompt.append("The current plan needs to be revised. Please create a new plan.\n\n");
        prompt.append("Original Task: ").append(context.getInput()).append("\n\n");
        prompt.append("Current Plan:\n");
        for (PlanStep step : plan.getSteps()) {
            prompt.append("  ").append(step.getIndex() + 1).append(". ")
                  .append(step.getDescription()).append("\n");
        }
        
        prompt.append("\nExecution History:\n");
        for (int i = 0; i <= failedStepIndex && i < history.size(); i++) {
            ExecutionResult result = history.get(i);
            prompt.append("Step ").append(i + 1).append(": ");
            if (result.isSuccess()) {
                prompt.append("Success - ").append(result.getOutput());
            } else {
                prompt.append("Failed - ").append(result.getError());
            }
            prompt.append("\n");
        }
        
        prompt.append("\nStep ").append(failedStepIndex + 1).append(" failed. ");
        prompt.append("Please create a revised plan that addresses this issue.\n\n");
        prompt.append("Format: Same as before (PLAN: 1. ... 2. ...)");
        
        return prompt.toString();
    }

    private String buildSynthesisPrompt(AgentContext context, String executionResults) {
        return """
            Based on the following execution results, provide a final answer to the original question.
            
            Original Question: """ + context.getInput() + """
            
            Execution Results:
            """ + executionResults + """
            
            Please synthesize these results into a clear, concise final answer.
            """;
    }

    // ============ 解析方法 ============

    private Plan parsePlan(String response) {
        Plan plan = new Plan();
        List<PlanStep> steps = new ArrayList<>();
        
        boolean inPlan = false;
        int index = 0;
        
        for (String line : response.split("\n")) {
            line = line.trim();
            
            if (line.startsWith("PLAN:")) {
                inPlan = true;
                continue;
            }
            
            if (!inPlan || line.isEmpty()) {
                continue;
            }
            
            // 解析步骤（支持 "1." 或 "1)" 格式）
            if (line.matches("^\\d+[.\\)]\\s+.+")) {
                String content = line.replaceFirst("^\\d+[.\\)]\\s+", "");
                
                PlanStep step = new PlanStep();
                step.setIndex(index++);
                step.setDescription(content);
                step.setStatus(StepStatus.PENDING);
                
                // 解析工具调用（格式：描述 (Tool: tool_name)）
                if (content.contains("(Tool:")) {
                    int toolStart = content.indexOf("(Tool:") + 6;
                    int toolEnd = content.indexOf(")", toolStart);
                    if (toolEnd > toolStart) {
                        String toolInfo = content.substring(toolStart, toolEnd).trim();
                        String[] parts = toolInfo.split(" ", 2);
                        step.setToolName(parts[0]);
                        if (parts.length > 1) {
                            step.setToolParams(parts[1]);
                        }
                    }
                }
                
                steps.add(step);
            }
        }
        
        plan.setSteps(steps);
        return plan;
    }

    private int findReplanStepIndex(Plan plan, int currentIndex) {
        // 找到重规划后应该继续的步骤索引
        if (plan.getReplanFromStep() != null) {
            return plan.getReplanFromStep();
        }
        return currentIndex;
    }

    private String formatErrorResult(Plan plan, List<ExecutionResult> history) {
        StringBuilder result = new StringBuilder();
        result.append("任务执行失败。\n\n");
        result.append("执行计划:\n");
        for (PlanStep step : plan.getSteps()) {
            result.append("  ").append(step.getIndex() + 1).append(". ")
                  .append(step.getDescription());
            if (step.getStatus() == StepStatus.COMPLETED) {
                result.append(" ✓");
            } else if (step.getStatus() == StepStatus.FAILED) {
                result.append(" ✗ (").append(step.getError()).append(")");
            }
            result.append("\n");
        }
        return result.toString();
    }

    @Override
    public String getName() {
        return "plan-and-execute";
    }

    @Override
    public String getDescription() {
        return "Plan-and-Execute - 先规划后执行，支持动态重规划";
    }

    @Override
    public boolean requiresTools() {
        return true;
    }

    @Override
    public String getPromptTemplate() {
        return """
            You are using Plan-and-Execute reasoning mode.
            
            This mode works in three phases:
            1. Plan: Break down the task into a sequence of steps
            2. Execute: Execute each step in order
            3. Replan: Adjust the plan if execution fails
            """;
    }

    // ============ 数据类 ============

    @Builder
    public record PlanConfig(
            int maxReplans,           // 最大重规划次数
            boolean includePlanInOutput  // 输出中是否包含计划
    ) {
        public static PlanConfig defaults() {
            return PlanConfig.builder()
                    .maxReplans(2)
                    .includePlanInOutput(true)
                    .build();
        }
    }

    @Data
    public static class Plan {
        private List<PlanStep> steps = new ArrayList<>();
        private Integer replanFromStep;
        private int replanCount;
    }

    @Data
    public static class PlanStep {
        private int index;
        private String description;
        private StepStatus status = StepStatus.PENDING;
        private String toolName;
        private String toolParams;
        private String result;
        private String error;
    }

    public enum StepStatus {
        PENDING, COMPLETED, FAILED, SKIPPED
    }

    @Data
    @Builder
    public static class ExecutionResult {
        private int stepIndex;
        private String output;
        private boolean success;
        private String error;
        private List<PlanStep> newSteps;  // 动态添加的步骤
    }
}
