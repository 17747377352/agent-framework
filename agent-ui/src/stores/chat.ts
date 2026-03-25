import { defineStore } from 'pinia'
import { ref, computed } from 'vue'
import type { Message, ReActStepInfo } from '@/types/agent'
import { sendMessageStream } from '@/api/agent'
import { v4 as uuidv4 } from 'uuid'

/**
 * 聊天状态管理
 */
export const useChatStore = defineStore('chat', () => {
  // State
  const messages = ref<Message[]>([])
  const currentSessionId = ref<string>('')
  const isStreaming = ref(false)
  const streamingContent = ref('')
  const currentSteps = ref<ReActStepInfo[]>([])

  // Getters
  const hasMessages = computed(() => messages.value.length > 0)
  const currentMessage = computed(() => {
    if (!isStreaming.value) return null
    return {
      id: 'streaming',
      role: 'agent' as const,
      content: streamingContent.value,
      timestamp: Date.now(),
      steps: currentSteps.value,
      isStreaming: true
    }
  })

  // Actions
  const addMessage = (message: Omit<Message, 'id' | 'timestamp'>) => {
    const newMessage: Message = {
      ...message,
      id: uuidv4(),
      timestamp: Date.now()
    }
    messages.value.push(newMessage)
    saveToLocalStorage()
  }

  const sendChatMessage = async (content: string) => {
    if (isStreaming.value) return

    // 添加用户消息
    addMessage({ role: 'user', content })

    // 重置流式状态
    isStreaming.value = true
    streamingContent.value = ''
    currentSteps.value = []

    // 保存当前步骤的引用，用于回调中
    const steps: ReActStepInfo[] = []
    let finalContent = ''

    // 调用流式 API
    return new Promise<void>((resolve) => {
      sendMessageStream(
        {
          message: content,
          sessionId: currentSessionId.value || undefined,
          streaming: true
        },
        (response) => {
          console.log('Stream response:', response.type, response)
          if (response.type === 'message') {
            streamingContent.value = response.content || ''
            finalContent = response.content || ''
          } else if (response.type === 'step' && response.stepInfo) {
            steps.push(response.stepInfo)
            currentSteps.value = [...steps]
          } else if (response.type === 'error') {
            finalContent = `错误: ${response.error}`
            streamingContent.value = finalContent
          } else if (response.type === 'complete') {
            // 完成事件，将在 onComplete 中处理
            console.log('Received complete event')
          }
        },
        (error) => {
          console.error('Stream error:', error)
          finalContent = `错误: ${error.message}`
          streamingContent.value = finalContent
          
          // 错误时也要保存消息
          addMessage({
            role: 'agent',
            content: finalContent,
            steps: [...steps]
          })
          
          isStreaming.value = false
          streamingContent.value = ''
          currentSteps.value = []
          resolve()
        },
        () => {
          // 流式完成，保存消息
          console.log('Stream complete, saving message:', finalContent)
          if (finalContent || steps.length > 0) {
            addMessage({
              role: 'agent',
              content: finalContent,
              steps: [...steps]
            })
          }
          
          isStreaming.value = false
          streamingContent.value = ''
          currentSteps.value = []
          resolve()
        }
      )
    })
  }

  const clearMessages = () => {
    messages.value = []
    currentSessionId.value = ''
    saveToLocalStorage()
  }

  const setSessionId = (sessionId: string) => {
    currentSessionId.value = sessionId
  }

  const saveToLocalStorage = () => {
    localStorage.setItem('chat_messages', JSON.stringify(messages.value))
    localStorage.setItem('chat_session_id', currentSessionId.value)
  }

  const loadFromLocalStorage = () => {
    const saved = localStorage.getItem('chat_messages')
    if (saved) {
      try {
        messages.value = JSON.parse(saved)
      } catch (e) {
        console.error('Failed to load messages:', e)
      }
    }
    currentSessionId.value = localStorage.getItem('chat_session_id') || ''
  }

  return {
    messages,
    currentSessionId,
    isStreaming,
    streamingContent,
    currentSteps,
    hasMessages,
    currentMessage,
    addMessage,
    sendChatMessage,
    clearMessages,
    setSessionId,
    loadFromLocalStorage,
    saveToLocalStorage
  }
})
