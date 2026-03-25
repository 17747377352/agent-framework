<template>
  <div class="chat-container">
    <div ref="messagesRef" class="messages-area">
      <!-- 空状态 -->
      <div v-if="!hasMessages" class="empty-state">
        <el-icon :size="64" color="#dcdfe6"><ChatRound /></el-icon>
        <h3>开始对话</h3>
        <p>输入问题开始与 Agent 交流</p>
      </div>
      
      <!-- 消息列表 -->
      <template v-else>
        <ChatMessage
          v-for="message in chatStore.messages"
          :key="message.id"
          :role="message.role"
          :content="message.content"
          :timestamp="message.timestamp"
          :steps="message.steps"
        />
        
        <!-- 流式消息 -->
        <ChatMessage
          v-if="currentMessage"
          :role="currentMessage.role"
          :content="currentMessage.content"
          :timestamp="currentMessage.timestamp"
          :steps="currentMessage.steps"
          :is-streaming="true"
        />
      </template>
    </div>
    
    <!-- 输入区域 -->
    <ChatInput
      :is-loading="isStreaming"
      @send="handleSend"
    />
  </div>
</template>

<script setup lang="ts">
import { ref, computed, watch, nextTick } from 'vue'
import { ChatRound } from '@element-plus/icons-vue'
import ChatMessage from './ChatMessage.vue'
import ChatInput from './ChatInput.vue'
import { useChatStore } from '@/stores/chat'

const chatStore = useChatStore()
const messagesRef = ref<HTMLDivElement>()

const hasMessages = computed(() => chatStore.hasMessages)
const isStreaming = computed(() => chatStore.isStreaming)
const currentMessage = computed(() => chatStore.currentMessage)

// 自动滚动到底部
const scrollToBottom = async () => {
  await nextTick()
  if (messagesRef.value) {
    messagesRef.value.scrollTop = messagesRef.value.scrollHeight
  }
}

// 监听消息变化
watch(() => chatStore.messages.length, scrollToBottom)
watch(() => chatStore.streamingContent, scrollToBottom)

const handleSend = async (message: string) => {
  await chatStore.sendChatMessage(message)
}
</script>

<style scoped>
.chat-container {
  display: flex;
  flex-direction: column;
  height: 100%;
  background: #fff;
}

.messages-area {
  flex: 1;
  overflow-y: auto;
  padding: 20px 0;
}

.empty-state {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  height: 100%;
  color: #909399;
}

.empty-state h3 {
  margin: 16px 0 8px;
  font-size: 18px;
  font-weight: 500;
}

.empty-state p {
  font-size: 14px;
}
</style>
