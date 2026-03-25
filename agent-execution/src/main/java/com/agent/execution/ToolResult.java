package com.agent.execution;

import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

/**
 * 工具执行结果
 * 封装工具执行的输出和元数据
 */
@Data
@Builder
public class ToolResult {
    
    /**
     * 执行是否成功
     */
    @Builder.Default
    private boolean success = true;
    
    /**
     * 结果内容（文本形式）
     * 作为 Observation 返回给 LLM
     */
    private String content;
    
    /**
     * 结构化数据
     * 可用于程序化处理
     */
    @Builder.Default
    private Map<String, Object> data = new HashMap<>();
    
    /**
     * 错误信息（失败时）
     */
    private String error;
    
    /**
     * 执行耗时（毫秒）
     */
    private Long executionTime;
    
    /**
     * 执行开始时间
     */
    @Builder.Default
    private Instant startTime = Instant.now();
    
    /**
     * 执行结束时间
     */
    private Instant endTime;
    
    /**
     * 额外元数据
     */
    @Builder.Default
    private Map<String, Object> metadata = new HashMap<>();
    
    /**
     * 创建成功结果
     * 
     * @param content 结果内容
     * @return 成功结果对象
     */
    public static ToolResult success(String content) {
        return ToolResult.builder()
            .success(true)
            .content(content)
            .endTime(Instant.now())
            .build();
    }
    
    /**
     * 创建带数据的成功结果
     * 
     * @param content 结果内容
     * @param data 结构化数据
     * @return 成功结果对象
     */
    public static ToolResult success(String content, Map<String, Object> data) {
        return ToolResult.builder()
            .success(true)
            .content(content)
            .data(data)
            .endTime(Instant.now())
            .build();
    }
    
    /**
     * 创建失败结果
     * 
     * @param error 错误信息
     * @return 失败结果对象
     */
    public static ToolResult failure(String error) {
        return ToolResult.builder()
            .success(false)
            .error(error)
            .content("执行失败: " + error)
            .endTime(Instant.now())
            .build();
    }
    
    /**
     * 创建失败结果（带异常）
     * 
     * @param error 错误信息
     * @param exception 异常对象
     * @return 失败结果对象
     */
    public static ToolResult failure(String error, Throwable exception) {
        return ToolResult.builder()
            .success(false)
            .error(error)
            .content("执行失败: " + error + " - " + exception.getMessage())
            .metadata(Map.of("exception", exception.getClass().getName()))
            .endTime(Instant.now())
            .build();
    }
    
    /**
     * 添加数据项
     * 
     * @param key 键
     * @param value 值
     * @return this（链式调用）
     */
    public ToolResult withData(String key, Object value) {
        this.data.put(key, value);
        return this;
    }
    
    /**
     * 添加元数据
     * 
     * @param key 键
     * @param value 值
     * @return this（链式调用）
     */
    public ToolResult withMetadata(String key, Object value) {
        this.metadata.put(key, value);
        return this;
    }
    
    /**
     * 计算执行耗时
     * 
     * @return 执行耗时毫秒数
     */
    public long calculateExecutionTime() {
        if (startTime != null && endTime != null) {
            return endTime.toEpochMilli() - startTime.toEpochMilli();
        }
        return executionTime != null ? executionTime : 0;
    }
    
    /**
     * 获取结果的字符串表示
     * 
     * @return 结果字符串
     */
    @Override
    public String toString() {
        if (success) {
            return content != null ? content : "执行成功";
        } else {
            return error != null ? error : "执行失败";
        }
    }
}
