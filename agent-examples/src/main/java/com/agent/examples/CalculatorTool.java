package com.agent.examples;

import com.agent.execution.Tool;
import com.agent.execution.ToolResult;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;

/**
 * 计算器工具
 * 演示如何实现一个支持数学运算的工具
 */
@Slf4j
public class CalculatorTool implements Tool<CalculatorTool.Params> {
    
    private final ObjectMapper objectMapper = new ObjectMapper();
    
    /**
     * 工具参数类
     */
    @Data
    public static class Params {
        private double a;
        private double b;
        private String operation; // add, subtract, multiply, divide, power, sqrt
    }
    
    @Override
    public String getName() {
        return "calculator";
    }
    
    @Override
    public String getDescription() {
        return "执行数学计算。支持的操作：add(加法), subtract(减法), multiply(乘法), divide(除法), power(幂运算), sqrt(平方根)";
    }
    
    @Override
    public String getParametersSchema() {
        return """
            {
              "type": "object",
              "properties": {
                "a": {
                  "type": "number",
                  "description": "第一个操作数"
                },
                "b": {
                  "type": "number",
                  "description": "第二个操作数（sqrt 不需要）"
                },
                "operation": {
                  "type": "string",
                  "description": "操作类型",
                  "enum": ["add", "subtract", "multiply", "divide", "power", "sqrt"]
                }
              },
              "required": ["a", "operation"]
            }
            """;
    }
    
    @Override
    public Class<Params> getParameterType() {
        return Params.class;
    }
    
    @Override
    public ToolResult execute(String params) {
        log.info("Calculator executing with params: {}", params);
        
        try {
            // 解析参数
            Params p = objectMapper.readValue(params, Params.class);
            
            // 验证参数
            if (!validate(p)) {
                return ToolResult.failure("Invalid parameters");
            }
            
            // 执行计算
            double result = calculate(p);
            
            // 格式化结果
            String operationStr = formatOperation(p);
            String content = String.format("%s = %.4f", operationStr, result);
            
            return ToolResult.success(content)
                .withData("result", result)
                .withData("operation", p.getOperation())
                .withMetadata("raw_result", result);
                
        } catch (Exception e) {
            log.error("Calculator execution failed", e);
            return ToolResult.failure("Calculation failed: " + e.getMessage(), e);
        }
    }
    
    /**
     * 执行具体计算
     */
    private double calculate(Params p) {
        String op = p.getOperation().toLowerCase();
        double a = p.getA();
        double b = p.getB();
        
        return switch (op) {
            case "add" -> a + b;
            case "subtract" -> a - b;
            case "multiply" -> a * b;
            case "divide" -> {
                if (b == 0) throw new ArithmeticException("Division by zero");
                yield a / b;
            }
            case "power" -> Math.pow(a, b);
            case "sqrt" -> Math.sqrt(a);
            default -> throw new IllegalArgumentException("Unknown operation: " + op);
        };
    }
    
    /**
     * 格式化操作字符串
     */
    private String formatOperation(Params p) {
        String op = p.getOperation().toLowerCase();
        double a = p.getA();
        double b = p.getB();
        
        return switch (op) {
            case "add" -> String.format("%.2f + %.2f", a, b);
            case "subtract" -> String.format("%.2f - %.2f", a, b);
            case "multiply" -> String.format("%.2f * %.2f", a, b);
            case "divide" -> String.format("%.2f / %.2f", a, b);
            case "power" -> String.format("%.2f ^ %.2f", a, b);
            case "sqrt" -> String.format("sqrt(%.2f)", a);
            default -> String.format("%.2f %s %.2f", a, op, b);
        };
    }
    
    @Override
    public String getCategory() {
        return "math";
    }
    
    @Override
    public boolean validate(Params params) {
        if (params == null || params.getOperation() == null) {
            return false;
        }
        
        String op = params.getOperation().toLowerCase();
        
        // sqrt 只需要一个参数
        if ("sqrt".equals(op)) {
            return params.getA() >= 0; // 负数不能开方
        }
        
        // 其他操作需要两个参数
        return true;
    }
}
