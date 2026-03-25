package com.agent.core;

// Plan is in the same package now

/**
 * 规划器接口
 * 将复杂任务分解为可执行的子任务
 */
public interface Planner {
    
    /**
     * 创建任务计划
     * 将用户输入分解为一系列可执行的步骤
     * 
     * @param context Agent 上下文
     * @return 执行计划
     */
    Plan createPlan(AgentContext context);
    
    /**
     * 规划器名称
     */
    String getName();
    
    /**
     * 规划器描述
     */
    String getDescription();
}
