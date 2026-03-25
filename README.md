# Agent Framework

一个模块化、可扩展的 Java Agent 框架，支持 **感知-推理-决策-执行-反馈** 的完整循环。

## 核心特性

- 🔁 **ReAct 推理** - Thought → Action → Observation 循环
- 🧠 **CoT 思维链** - 逐步推理解决复杂问题
- 🛠️ **工具系统** - 工具注册与执行
- 💾 **记忆系统** - 短期/长期记忆层次
- 📋 **任务规划** - 复杂任务分解与执行（Plan & Task）
- 🎯 **决策引擎** - 智能决策与工具选择

## 架构概览

```
┌─────────┐    ┌─────────┐    ┌─────────┐    ┌─────────┐    ┌─────────┐
│  输入    │ → │  推理    │ → │  规划    │ → │  决策    │ → │  执行    │
│ (感知)   │    │(Reason) │    │ (Plan)  │    │(Decide) │    │  (Act)  │
└─────────┘    └─────────┘    └─────────┘    └─────────┘    └────┬────┘
     ↑─────────────────────────────────────────────────────────────┘
                           (反馈循环)
```

## 技术栈

### 后端
- **Java**: 17
- **Spring Boot**: 3.3.2
- **Spring AI Alibaba**: 1.0.0-M6.1
- **Maven**: 3.6+

### 前端
- **Vue 3**: 组合式 API + TypeScript
- **Element Plus**: UI 组件库
- **Pinia**: 状态管理
- **Vite**: 构建工具
- **Axios**: HTTP 客户端
- **Marked**: Markdown 渲染
- **highlight.js**: 代码高亮

## 项目结构

```
agent-framework/
├── agent-core/              # 核心框架
│   ├── Agent.java           # Agent 基类
│   ├── AgentContext.java    # 上下文容器
│   ├── AgentConfig.java     # 配置类
│   ├── Memory.java          # 记忆接口
│   ├── Reasoner.java        # 推理引擎接口
│   ├── Planner.java         # 规划器接口
│   ├── DecisionEngine.java  # 决策引擎接口
│   ├── Plan.java            # 执行计划
│   └── Task.java            # 任务步骤
├── agent-llm/               # LLM 集成
│   ├── LLMProvider.java     # LLM 提供者接口
│   └── SpringAiLLMProvider.java # Spring AI 实现
├── agent-execution/         # 工具系统
│   ├── Tool.java            # 工具接口
│   ├── ToolResult.java      # 工具结果
│   └── ToolRegistry.java    # 工具注册中心
├── agent-memory/            # 记忆系统
│   └── InMemoryMemory.java  # 内存记忆实现
├── agent-reasoning/         # 推理引擎
│   ├── ReActReasoner.java   # ReAct 推理
│   └── CoTReasoner.java     # Chain-of-Thought 推理
├── agent-examples/          # 示例应用
│   ├── MathAgent.java       # 数学解题 Agent（ReAct 示例）
│   ├── CalculatorTool.java  # 计算器工具
│   └── AgentExamplesApplication.java
├── agent-starter/           # Spring Boot Starter
│   └── AgentAutoConfiguration.java
└── agent-ui/                # Vue 前端
    ├── src/
    │   ├── api/             # API 接口
    │   ├── components/      # Vue 组件
    │   ├── stores/          # Pinia 状态管理
    │   ├── types/           # TypeScript 类型
    │   └── views/           # 页面视图
    └── package.json
```

## 快速开始

### 1. 克隆并构建

```bash
cd /Users/gongxuesong/Work/individual/SpringAI/agent-framework

# 编译并安装到本地 Maven 仓库
mvn clean install -DskipTests
```

### 2. 配置 API Key

编辑 `agent-examples/src/main/resources/application.yml`：

```yaml
server:
  port: 8081

spring:
  ai:
    dashscope:
      api-key: your-dashscope-api-key  # 替换为你的 DashScope API Key
      chat:
        model: qwen-turbo              # 模型名称

logging:
  level:
    com.agent: DEBUG
```

### 3. 运行方式（选择一种）

#### 方式一：一键启动脚本（推荐）

```bash
./start.sh
```

脚本会自动启动后端（端口 8081）和前端（端口 5173）。

#### 方式二：手动启动

**启动后端：**
```bash
mvn spring-boot:run -pl agent-examples
```

**启动前端：**
```bash
cd agent-ui
npm install  # 首次运行
npm run dev
```

访问 http://localhost:5173 打开交互界面

运行成功后将看到：
```
========================================
     Agent Framework Demo Started
========================================
问题: 计算 123 + 456 等于多少？
...
答案: 123 + 456 等于 579

问题: 如果 3 个苹果 12 元，5 个苹果多少钱？
...
答案: 20
```

## 创建自定义 Agent

### 1. 创建工具

```java
public class CalculatorTool implements Tool<CalculatorTool.Params> {
    
    @Data
    public static class Params {
        private double a;
        private double b;
        private String operation; // add, subtract, multiply, divide
    }
    
    @Override
    public String getName() {
        return "calculator";
    }
    
    @Override
    public String getDescription() {
        return "执行数学计算";
    }
    
    @Override
    public String getParametersSchema() {
        return """
            {
              "type": "object",
              "properties": {
                "a": {"type": "number"},
                "b": {"type": "number"},
                "operation": {"type": "string", "enum": ["add", "subtract", "multiply", "divide"]}
              },
              "required": ["a", "operation"]
            }
            """;
    }
    
    @Override
    public ToolResult execute(String params) {
        // 解析并执行计算...
        return ToolResult.success("计算结果");
    }
}
```

### 2. 创建 Agent

```java
@Component
public class MathAgent extends Agent {
    
    private final LLMProvider llmProvider;
    
    public MathAgent(LLMProvider llmProvider) {
        super();
        this.llmProvider = llmProvider;
        this.config = AgentConfig.builder()
            .name("MathAgent")
            .description("数学解题 Agent")
            .maxSteps(10)
            .build();
    }
    
    @Override
    protected void configure() {
        // 设置 LLM
        super.withLLM(llmProvider);
        
        // 注册工具
        withTool(new CalculatorTool());
        
        // 设置推理器
        withReasoner(new ReActReasoner(llmProvider, getToolRegistry(), 10));
        
        // 设置记忆
        withMemory(new InMemoryMemory());
    }
}
```

### 3. 使用 Agent

```java
@Service
public class MathService {
    
    @Autowired
    private MathAgent mathAgent;
    
    public String solve(String question) {
        return mathAgent.execute(question);
    }
}
```

## ReAct 推理示例

```
Question: 如果 3 个苹果 12 元，5 个苹果多少钱？

Step 1:
Thought: 首先需要求出一个苹果的价格
Action: calculator with {"a": 12, "b": 3, "operation": "divide"}
Observation: 12.00 / 3.00 = 4.0000

Step 2:
Thought: 每个苹果 4 元，计算 5 个苹果的价格
Action: calculator with {"a": 4, "b": 5, "operation": "multiply"}
Observation: 4.00 * 5.00 = 20.0000

Step 3:
Thought: 计算完成，5 个苹果 20 元
Answer: 20
```

## 配置说明

### 支持的模型

```yaml
# 通义千问系列
model: qwen-turbo      # 快速、经济
model: qwen-plus       # 平衡
model: qwen-max        # 最强能力
model: qwen3.5-plus    # 最新版本
```

### 配置优先级

1. **命令行参数**（最高优先级）
   ```bash
   mvn spring-boot:run -Dspring.ai.dashscope.api-key=xxx
   ```

2. **环境变量**
   ```bash
   export SPRING_AI_DASHSCOPE_API_KEY=xxx
   ```

3. **application.yml**（最低优先级）

## 模块说明

| 模块 | 职责 | 依赖 |
|------|------|------|
| agent-core | Agent 生命周期、上下文、事件 | agent-llm, agent-execution |
| agent-llm | LLM 提供者接口及 Spring AI 实现 | - |
| agent-execution | 工具定义、注册、执行 | - |
| agent-memory | 记忆存储（Redis/Milvus/内存） | agent-core |
| agent-reasoning | ReAct/CoT 推理引擎 | agent-core, agent-llm |
| agent-examples | 示例应用 | 所有模块 |
| agent-starter | Spring Boot 自动配置 | agent-core |

## 许可证

MIT License
