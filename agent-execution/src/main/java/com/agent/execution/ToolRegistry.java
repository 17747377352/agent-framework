package com.agent.execution;

import lombok.extern.slf4j.Slf4j;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * 工具注册中心
 * 管理所有可用的工具，支持注册、查找、分类检索
 */
@Slf4j
public class ToolRegistry {
    
    /**
     * 工具存储 Map
     * key: 工具名称（小写，用于快速查找）
     * value: 工具实例
     */
    private final Map<String, Tool<?>> tools = new ConcurrentHashMap<>();
    
    /**
     * 工具名称到原始名称的映射
     * 用于保留原始大小写
     */
    private final Map<String, String> nameMapping = new ConcurrentHashMap<>();
    
    /**
     * 默认构造函数
     */
    public ToolRegistry() {
        log.info("ToolRegistry initialized");
    }
    
    /**
     * 注册工具
     * 
     * @param tool 工具实例
     * @throws IllegalArgumentException 如果工具名称为空或已存在
     */
    public void register(Tool<?> tool) {
        if (tool == null) {
            throw new IllegalArgumentException("Tool cannot be null");
        }
        
        String name = tool.getName();
        if (name == null || name.trim().isEmpty()) {
            throw new IllegalArgumentException("Tool name cannot be empty");
        }
        
        String lowerName = name.toLowerCase();
        
        if (tools.containsKey(lowerName)) {
            log.warn("Tool '{}' is already registered, will be overwritten", name);
        }
        
        tools.put(lowerName, tool);
        nameMapping.put(lowerName, name);
        
        log.info("Registered tool: {} (category: {})", name, tool.getCategory());
    }
    
    /**
     * 批量注册工具
     * 
     * @param tools 工具列表
     */
    public void registerAll(List<Tool<?>> tools) {
        tools.forEach(this::register);
    }
    
    /**
     * 取消注册工具
     * 
     * @param name 工具名称
     * @return 被移除的工具，如果不存在返回 null
     */
    public Tool<?> unregister(String name) {
        if (name == null) {
            return null;
        }
        
        String lowerName = name.toLowerCase();
        Tool<?> removed = tools.remove(lowerName);
        nameMapping.remove(lowerName);
        
        if (removed != null) {
            log.info("Unregistered tool: {}", name);
        }
        
        return removed;
    }
    
    /**
     * 获取工具
     * 
     * @param name 工具名称
     * @return 工具实例，不存在返回 null
     */
    @SuppressWarnings("unchecked")
    public <T> Tool<T> getTool(String name) {
        if (name == null) {
            return null;
        }
        return (Tool<T>) tools.get(name.toLowerCase());
    }
    
    /**
     * 检查工具是否存在
     * 
     * @param name 工具名称
     * @return true 如果工具存在
     */
    public boolean hasTool(String name) {
        if (name == null) {
            return false;
        }
        return tools.containsKey(name.toLowerCase());
    }
    
    /**
     * 获取所有工具
     * 
     * @return 工具列表（不可修改）
     */
    public List<Tool<?>> getAllTools() {
        return Collections.unmodifiableList(new ArrayList<>(tools.values()));
    }
    
    /**
     * 获取所有工具名称
     * 
     * @return 工具名称列表
     */
    public List<String> getAllToolNames() {
        return new ArrayList<>(nameMapping.values());
    }
    
    /**
     * 按分类获取工具
     * 
     * @param category 分类名称
     * @return 该分类下的工具列表
     */
    public List<Tool<?>> getToolsByCategory(String category) {
        if (category == null) {
            return Collections.emptyList();
        }
        
        return tools.values().stream()
            .filter(tool -> category.equalsIgnoreCase(tool.getCategory()))
            .collect(Collectors.toList());
    }
    
    /**
     * 获取所有分类
     * 
     * @return 分类名称集合
     */
    public Set<String> getCategories() {
        return tools.values().stream()
            .map(Tool::getCategory)
            .collect(Collectors.toSet());
    }
    
    /**
     * 获取工具数量
     * 
     * @return 注册的工具数量
     */
    public int size() {
        return tools.size();
    }
    
    /**
     * 检查是否为空
     * 
     * @return true 如果没有注册任何工具
     */
    public boolean isEmpty() {
        return tools.isEmpty();
    }
    
    /**
     * 清空所有工具
     */
    public void clear() {
        tools.clear();
        nameMapping.clear();
        log.info("ToolRegistry cleared");
    }
    
    /**
     * 搜索工具（按名称或描述匹配）
     * 
     * @param keyword 关键词
     * @return 匹配的工具列表
     */
    public List<Tool<?>> search(String keyword) {
        if (keyword == null || keyword.trim().isEmpty()) {
            return getAllTools();
        }
        
        String lowerKeyword = keyword.toLowerCase();
        
        return tools.values().stream()
            .filter(tool -> 
                tool.getName().toLowerCase().contains(lowerKeyword) ||
                (tool.getDescription() != null && 
                 tool.getDescription().toLowerCase().contains(lowerKeyword))
            )
            .collect(Collectors.toList());
    }
    
    /**
     * 获取所有工具的 Schema 描述
     * 用于构建 LLM 的 function calling 提示
     * 
     * @return 工具 Schema 列表
     */
    public List<ToolSchema> getToolSchemas() {
        return tools.values().stream()
            .map(tool -> new ToolSchema(
                tool.getName(),
                tool.getDescription(),
                tool.getParametersSchema()
            ))
            .collect(Collectors.toList());
    }
    
    /**
     * 获取工具 Schema 的 JSON 格式
     * 便于 LLM 解析
     * 
     * @return JSON 格式的工具定义
     */
    public String getToolsDescription() {
        StringBuilder sb = new StringBuilder();
        sb.append("Available tools:\n\n");
        
        for (Tool<?> tool : tools.values()) {
            sb.append("Tool: ").append(tool.getName()).append("\n");
            sb.append("Description: ").append(tool.getDescription()).append("\n");
            sb.append("Parameters: ").append(tool.getParametersSchema()).append("\n\n");
        }
        
        return sb.toString();
    }
    
    /**
     * 工具 Schema 记录
     */
    public record ToolSchema(String name, String description, String parametersSchema) {}
    
    @Override
    public String toString() {
        return "ToolRegistry{size=" + size() + ", tools=" + getAllToolNames() + "}";
    }
}
