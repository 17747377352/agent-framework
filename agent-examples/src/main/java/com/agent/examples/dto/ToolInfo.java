package com.agent.examples.dto;

import lombok.Builder;
import lombok.Data;

/**
 * 工具信息 DTO
 */
@Data
@Builder
public class ToolInfo {
    
    /**
     * 工具名称
     */
    private String name;
    
    /**
     * 工具描述
     */
    private String description;
    
    /**
     * 参数 JSON Schema
     */
    private String parametersSchema;
    
    /**
     * 工具分类
     */
    private String category;
}
