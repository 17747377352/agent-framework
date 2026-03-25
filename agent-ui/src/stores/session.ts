import { defineStore } from 'pinia'
import { ref, computed } from 'vue'
import type { SessionInfo } from '@/types/agent'
import { getSessions, deleteSession as apiDeleteSession } from '@/api/session'

/**
 * 会话状态管理
 */
export const useSessionStore = defineStore('session', () => {
  // State
  const sessions = ref<SessionInfo[]>([])
  const loading = ref(false)
  const currentSessionId = ref<string>('')

  // Getters
  const sessionList = computed(() => {
    return [...sessions.value].sort((a, b) => 
      new Date(b.updatedAt).getTime() - new Date(a.updatedAt).getTime()
    )
  })

  const currentSession = computed(() => {
    return sessions.value.find(s => s.sessionId === currentSessionId.value)
  })

  // Actions
  const fetchSessions = async () => {
    loading.value = true
    try {
      const data = await getSessions()
      sessions.value = data
    } catch (error) {
      console.error('Failed to fetch sessions:', error)
    } finally {
      loading.value = false
    }
  }

  const createSession = (title: string): string => {
    const sessionId = `session-${Date.now()}`
    const newSession: SessionInfo = {
      sessionId,
      title: title.slice(0, 20) + (title.length > 20 ? '...' : ''),
      messageCount: 0,
      createdAt: new Date().toISOString(),
      updatedAt: new Date().toISOString()
    }
    sessions.value.unshift(newSession)
    currentSessionId.value = sessionId
    saveToLocalStorage()
    return sessionId
  }

  const deleteSession = async (sessionId: string) => {
    try {
      await apiDeleteSession(sessionId)
      sessions.value = sessions.value.filter(s => s.sessionId !== sessionId)
      if (currentSessionId.value === sessionId) {
        currentSessionId.value = ''
      }
      saveToLocalStorage()
    } catch (error) {
      console.error('Failed to delete session:', error)
    }
  }

  const selectSession = (sessionId: string) => {
    currentSessionId.value = sessionId
    localStorage.setItem('current_session_id', sessionId)
  }

  const updateSessionMessageCount = (sessionId: string, count: number) => {
    const session = sessions.value.find(s => s.sessionId === sessionId)
    if (session) {
      session.messageCount = count
      session.updatedAt = new Date().toISOString()
      saveToLocalStorage()
    }
  }

  const saveToLocalStorage = () => {
    localStorage.setItem('sessions', JSON.stringify(sessions.value))
  }

  const loadFromLocalStorage = () => {
    const saved = localStorage.getItem('sessions')
    if (saved) {
      try {
        sessions.value = JSON.parse(saved)
      } catch (e) {
        console.error('Failed to load sessions:', e)
      }
    }
    currentSessionId.value = localStorage.getItem('current_session_id') || ''
  }

  return {
    sessions,
    loading,
    currentSessionId,
    sessionList,
    currentSession,
    fetchSessions,
    createSession,
    deleteSession,
    selectSession,
    updateSessionMessageCount,
    loadFromLocalStorage
  }
})
