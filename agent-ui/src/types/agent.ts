/**
 * Agent 类型定义
 */

// 聊天请求
export interface ChatRequest {
  message: string
  sessionId?: string
  configOverrides?: Record<string, unknown>
  streaming?: boolean
}

// ReAct 步骤信息
export interface ReActStepInfo {
  stepNumber: number
  stepType: 'thought' | 'action' | 'observation'
  thought?: string
  toolName?: string
  toolParams?: string
  observation?: string
  status: 'running' | 'completed' | 'error'
  duration?: number
}

// 聊天响应
export interface ChatResponse {
  type: 'message' | 'step' | 'complete' | 'error'
  sessionId: string
  content?: string
  stepInfo?: ReActStepInfo
  role?: 'user' | 'agent'
  timestamp: string
  error?: string
}

// Agent 配置
export interface AgentConfig {
  name: string
  description?: string
  systemPrompt: string
  maxSteps: number
  temperature: number
  maxTokens: number
  memoryEnabled: boolean
  toolsEnabled: boolean
  reasoningEnabled: boolean
  reasoningMode: 'react' | 'cot'
  model: string
}

// 会话信息
export interface SessionInfo {
  sessionId: string
  title: string
  messageCount: number
  createdAt: string
  updatedAt: string
}

// 工具信息
export interface ToolInfo {
  name: string
  description: string
  parametersSchema: string
  category: string
}

// 消息
export interface Message {
  id: string
  role: 'user' | 'agent'
  content: string
  timestamp: number
  steps?: ReActStepInfo[]
  isStreaming?: boolean
}
