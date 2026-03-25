package com.agent.core;

import lombok.Builder;
import lombok.Data;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 任务步骤
 * 计划中的原子执行单元
 */
@Data
@Builder
public class Task {
    
    /**
     * 任务唯一标识
     */
    @Builder.Default
    private String id = UUID.randomUUID().toString();
    
    /**
     * 任务名称
     */
    private String name;
    
    /**
     * 任务描述
     */
    private String description;
    
    /**
     * 任务类型
     */
    private Type type;
    
    /**
     * 任务目标/输入
     */
    private String goal;
    
    /**
     * 需要的工具名称（如果是工具调用类型）
     */
    private String toolName;
    
    /**
     * 工具参数
     */
    @Builder.Default
    private Map<String, Object> toolParams = new HashMap<>();
    
    /**
     * 任务执行结果
     */
    private String result;
    
    /**
     * 任务状态
     */
    @Builder.Default
    private Status status = Status.PENDING;
    
    /**
     * 依赖的前置任务ID列表
     */
    @Builder.Default
    private java.util.List<String> dependencies = new java.util.ArrayList<>();
    
    /**
     * 额外元数据
     */
    @Builder.Default
    private Map<String, Object> metadata = new HashMap<>();
    
    /**
     * 标记为完成
     * 
     * @param result 执行结果
     */
    public void complete(String result) {
        this.result = result;
        this.status = Status.COMPLETED;
    }
    
    /**
     * 标记为失败
     * 
     * @param error 错误信息
     */
    public void fail(String error) {
        this.result = error;
        this.status = Status.FAILED;
    }
    
    /**
     * 标记为执行中
     */
    public void start() {
        this.status = Status.EXECUTING;
    }
    
    /**
     * 检查是否已完成
     * 
     * @return true 如果任务已完成
     */
    public boolean isCompleted() {
        return status == Status.COMPLETED;
    }
    
    /**
     * 检查是否失败
     * 
     * @return true 如果任务执行失败
     */
    public boolean isFailed() {
        return status == Status.FAILED;
    }
    
    /**
     * 检查是否可以执行（前置依赖是否都已完成）
     * 
     * @param completedTaskIds 已完成任务的ID集合
     * @return true 如果所有依赖都已满足
     */
    public boolean canExecute(java.util.Set<String> completedTaskIds) {
        if (dependencies == null || dependencies.isEmpty()) {
            return true;
        }
        return completedTaskIds.containsAll(dependencies);
    }
    
    /**
     * 任务类型枚举
     */
    public enum Type {
        REASONING,   // 推理任务
        TOOL_CALL,   // 工具调用
        LLM_CALL,    // LLM 调用
        SUB_PLAN,    // 子计划
        CONDITIONAL, // 条件任务
        LOOP         // 循环任务
    }
    
    /**
     * 任务状态枚举
     */
    public enum Status {
        PENDING,     // 待执行
        EXECUTING,   // 执行中
        COMPLETED,   // 已完成
        FAILED,      // 失败
        SKIPPED      // 跳过
    }
    
    /**
     * 创建推理任务
     */
    public static Task reasoning(String name, String description, String goal) {
        return Task.builder()
            .name(name)
            .description(description)
            .type(Type.REASONING)
            .goal(goal)
            .build();
    }
    
    /**
     * 创建工具调用任务
     */
    public static Task toolCall(String name, String description, String toolName, Map<String, Object> params) {
        return Task.builder()
            .name(name)
            .description(description)
            .type(Type.TOOL_CALL)
            .toolName(toolName)
            .toolParams(params != null ? params : new HashMap<>())
            .build();
    }
    
    /**
     * 创建 LLM 调用任务
     */
    public static Task llmCall(String name, String description, String prompt) {
        return Task.builder()
            .name(name)
            .description(description)
            .type(Type.LLM_CALL)
            .goal(prompt)
            .build();
    }
    
    @Override
    public String toString() {
        return String.format("Task[id=%s, name=%s, type=%s, status=%s]", 
            id, name, type, status);
    }
}
