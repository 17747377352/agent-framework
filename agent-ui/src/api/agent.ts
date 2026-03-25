import request from '@/utils/request'
import type { ChatRequest, ChatResponse, AgentConfig, ToolInfo } from '@/types/agent'

/**
 * Agent API
 */

// 辅助函数：处理 SSE 数据行
const processLine = (line: string, onMessage: (response: ChatResponse) => void) => {
  const trimmedLine = line.trim()
  if (!trimmedLine) return
  
  // 处理 SSE 格式: data: {...}
  if (trimmedLine.startsWith('data:')) {
    const json = trimmedLine.slice(5).trim()
    if (json && json !== '[DONE]') {
      try {
        const data: ChatResponse = JSON.parse(json)
        onMessage(data)
      } catch (e) {
        console.error('Parse SSE data error:', e, 'Line:', trimmedLine)
      }
    }
  } else if (trimmedLine.startsWith('{')) {
    // 直接是 JSON 格式（非标准 SSE）
    try {
      const data: ChatResponse = JSON.parse(trimmedLine)
      onMessage(data)
    } catch (e) {
      console.error('Parse JSON error:', e, 'Line:', trimmedLine)
    }
  }
}

// 发送消息（非流式）
export const sendMessage = (data: ChatRequest): Promise<ChatResponse> => {
  return request.post('/agent/chat', data)
}

// 发送消息（流式 - SSE）
export const sendMessageStream = (
  data: ChatRequest,
  onMessage: (response: ChatResponse) => void,
  onError?: (error: Error) => void,
  onComplete?: () => void
): (() => void) => {
  const controller = new AbortController()
  
  fetch('/api/agent/chat/stream', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json'
    },
    body: JSON.stringify(data),
    signal: controller.signal
  })
    .then(async (response) => {
      if (!response.ok) {
        throw new Error(`HTTP error! status: ${response.status}`)
      }
      
      const reader = response.body?.getReader()
      if (!reader) {
        throw new Error('No response body')
      }
      
      const decoder = new TextDecoder()
      let buffer = ''
      
      while (true) {
        const { done, value } = await reader.read()
        if (done) {
          // 处理 buffer 中剩余的数据
          if (buffer.trim()) {
            processLine(buffer.trim(), onMessage)
          }
          break
        }
        
        buffer += decoder.decode(value, { stream: true })
        const lines = buffer.split('\n')
        buffer = lines.pop() || ''
        
        for (const line of lines) {
          if (line.trim()) {
            processLine(line, onMessage)
          }
        }
      }
      
      onComplete?.()
    })
    .catch((error) => {
      if (error.name !== 'AbortError') {
        onError?.(error)
      }
    })
  
  // 返回取消函数
  return () => controller.abort()
}

// 获取配置
export const getConfig = (): Promise<AgentConfig> => {
  return request.get('/agent/config')
}

// 获取工具列表
export const getTools = (): Promise<ToolInfo[]> => {
  return request.get('/agent/tools')
}
