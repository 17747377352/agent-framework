package com.agent.core;

/**
 * 决策引擎接口
 * 根据推理结果决定下一步行动
 */
public interface DecisionEngine {
    
    /**
     * 执行决策
     * 基于当前上下文和推理结果，决定下一步行动
     * 
     * @param context Agent 上下文
     * @param thought 推理结果（思考过程）
     * @return 决策结果
     */
    Agent.Decision decide(AgentContext context, String thought);
    
    /**
     * 获取决策引擎名称
     * 
     * @return 引擎名称
     */
    String getName();
    
    /**
     * 获取决策引擎描述
     * 
     * @return 描述信息
     */
    String getDescription();
}
