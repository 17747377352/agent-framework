package com.agent.core;

/**
 * 推理引擎接口
 * 负责分析当前状态，生成 Thought（思考）或决策
 */
public interface Reasoner {
    
    /**
     * 执行推理
     * 根据当前上下文，分析状态并生成思考过程或决策
     * 
     * @param context Agent 上下文，包含历史、当前输入、记忆等信息
     * @return 推理结果（思考过程、行动建议或最终答案）
     */
    String reason(AgentContext context);
    
    /**
     * 获取推理引擎名称
     * 
     * @return 推理引擎标识，如 "cot", "react", "plan"
     */
    String getName();
    
    /**
     * 获取推理引擎描述
     * 
     * @return 描述信息
     */
    String getDescription();
    
    /**
     * 是否需要工具调用
     * 某些推理引擎可能需要调用工具来获取信息
     * 
     * @return true 如果需要工具支持
     */
    default boolean requiresTools() {
        return false;
    }
    
    /**
     * 是否支持流式推理
     * 
     * @return true 如果支持流式输出
     */
    default boolean supportsStreaming() {
        return false;
    }
    
    /**
     * 获取推理提示词模板
     * 用于构建给 LLM 的推理提示
     * 
     * @return 提示词模板
     */
    String getPromptTemplate();
}
