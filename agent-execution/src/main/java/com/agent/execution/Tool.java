package com.agent.execution;

/**
 * 工具接口
 * 所有可执行的工具都需要实现此接口
 * 
 * @param <T> 工具参数类型
 */
public interface Tool<T> {
    
    /**
     * 获取工具名称
     * 名称应具有描述性且唯一，用于 LLM 识别和调用
     * 
     * @return 工具名称，如 "calculator", "web_search", "file_reader"
     */
    String getName();
    
    /**
     * 获取工具描述
     * 描述应清晰说明工具的功能和使用场景，帮助 LLM 决策何时使用
     * 
     * @return 工具描述，如 "执行数学计算，支持加减乘除"
     */
    String getDescription();
    
    /**
     * 获取工具参数模式（JSON Schema）
     * 用于描述工具需要的参数结构，LLM 据此生成调用参数
     * 
     * @return 参数定义的 JSON Schema 字符串
     * @example {"type": "object", "properties": {"a": {"type": "number"}, "b": {"type": "number"}}, "required": ["a", "b"]}
     */
    String getParametersSchema();
    
    /**
     * 执行工具
     * 
     * @param params 工具参数（JSON 字符串）
     * @return 工具执行结果
     */
    ToolResult execute(String params);
    
    /**
     * 获取参数类型
     * 用于自动解析参数
     * 
     * @return 参数类类型
     */
    Class<T> getParameterType();
    
    /**
     * 验证参数是否有效
     * 
     * @param params 参数对象
     * @return 验证结果
     */
    default boolean validate(T params) {
        return params != null;
    }
    
    /**
     * 获取工具分类
     * 用于工具分组和检索
     * 
     * @return 分类名称，如 "math", "search", "file"
     */
    default String getCategory() {
        return "general";
    }
    
    /**
     * 是否允许并行执行
     * 某些工具可能需要串行执行
     * 
     * @return true 表示可以并行执行
     */
    default boolean isParallelizable() {
        return true;
    }
    
    /**
     * 获取超时时间（毫秒）
     * 默认 30 秒
     * 
     * @return 超时时间
     */
    default long getTimeout() {
        return 30000;
    }
}
