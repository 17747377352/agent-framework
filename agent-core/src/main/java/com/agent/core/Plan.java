package com.agent.core;

import lombok.Builder;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 执行计划
 * 包含一系列有序的任务步骤
 */
@Data
@Builder
public class Plan {
    
    /**
     * 计划唯一标识
     */
    @Builder.Default
    private String id = UUID.randomUUID().toString();
    
    /**
     * 计划目标
     */
    private String goal;
    
    /**
     * 任务步骤列表
     */
    @Builder.Default
    private List<Task> tasks = new ArrayList<>();
    
    /**
     * 当前执行到的步骤索引
     */
    @Builder.Default
    private int currentIndex = 0;
    
    /**
     * 计划状态
     */
    @Builder.Default
    private Status status = Status.PENDING;
    
    /**
     * 添加任务
     * 
     * @param task 任务对象
     * @return this（链式调用）
     */
    public Plan addTask(Task task) {
        this.tasks.add(task);
        return this;
    }
    
    /**
     * 获取当前任务
     * 
     * @return 当前任务，如果没有返回 null
     */
    public Task getCurrentTask() {
        if (currentIndex >= 0 && currentIndex < tasks.size()) {
            return tasks.get(currentIndex);
        }
        return null;
    }
    
    /**
     * 前进到下一步
     * 
     * @return 是否还有下一步
     */
    public boolean next() {
        if (currentIndex < tasks.size() - 1) {
            currentIndex++;
            return true;
        }
        return false;
    }
    
    /**
     * 检查是否完成
     * 
     * @return true 如果所有任务都已完成
     */
    public boolean isComplete() {
        return currentIndex >= tasks.size() - 1 && 
               (status == Status.COMPLETED || status == Status.FAILED);
    }
    
    /**
     * 标记为完成
     */
    public void markCompleted() {
        this.status = Status.COMPLETED;
    }
    
    /**
     * 标记为失败
     */
    public void markFailed() {
        this.status = Status.FAILED;
    }
    
    /**
     * 标记为执行中
     */
    public void markExecuting() {
        this.status = Status.EXECUTING;
    }
    
    /**
     * 获取进度百分比
     * 
     * @return 进度（0-100）
     */
    public int getProgress() {
        if (tasks.isEmpty()) return 0;
        return (currentIndex * 100) / tasks.size();
    }
    
    /**
     * 获取剩余任务数
     * 
     * @return 剩余任务数量
     */
    public int getRemainingTasks() {
        return tasks.size() - currentIndex;
    }
    
    /**
     * 计划状态枚举
     */
    public enum Status {
        PENDING,     // 待执行
        EXECUTING,   // 执行中
        COMPLETED,   // 已完成
        FAILED       // 执行失败
    }
    
    @Override
    public String toString() {
        return String.format("Plan[id=%s, goal=%s, tasks=%d, progress=%d%%]", 
            id, goal, tasks.size(), getProgress());
    }
}
