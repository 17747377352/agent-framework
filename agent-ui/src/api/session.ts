import request from '@/utils/request'
import type { SessionInfo, ChatResponse } from '@/types/agent'

/**
 * 会话 API
 */

// 获取会话列表
export const getSessions = (): Promise<SessionInfo[]> => {
  return request.get('/agent/sessions')
}

// 获取会话历史
export const getSessionHistory = (sessionId: string): Promise<ChatResponse[]> => {
  return request.get(`/agent/sessions/${sessionId}/history`)
}

// 删除会话
export const deleteSession = (sessionId: string): Promise<void> => {
  return request.delete(`/agent/sessions/${sessionId}`)
}
