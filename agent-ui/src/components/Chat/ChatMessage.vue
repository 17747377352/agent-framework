<template>
  <div :class="['message-item', role]">
    <div class="message-avatar">
      <el-avatar :size="36" :icon="role === 'user' ? User : ChatDotRound" />
    </div>
    <div class="message-content">
      <div class="message-header">
        <span class="role-name">{{ role === 'user' ? '用户' : 'Agent' }}</span>
        <span class="timestamp">{{ formatTime(timestamp) }}</span>
      </div>
      <div class="message-body">
        <div v-if="isStreaming" class="streaming-indicator">
          <span class="dot"></span>
          <span class="dot"></span>
          <span class="dot"></span>
        </div>
        <div class="message-text" v-html="renderedContent"></div>
        
        <!-- ReAct 步骤展示 -->
        <ReasoningSteps v-if="steps && steps.length > 0" :steps="steps" />
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { User, ChatDotRound } from '@element-plus/icons-vue'
import { marked } from 'marked'
import hljs from 'highlight.js'
import 'highlight.js/styles/github.css'
import ReasoningSteps from './ReasoningSteps.vue'
import type { ReActStepInfo } from '@/types/agent'

const props = defineProps<{
  role: 'user' | 'agent'
  content: string
  timestamp: number
  steps?: ReActStepInfo[]
  isStreaming?: boolean
}>()

// 配置 marked
marked.setOptions({
  highlight: (code, lang) => {
    if (lang && hljs.getLanguage(lang)) {
      return hljs.highlight(code, { language: lang }).value
    }
    return hljs.highlightAuto(code).value
  },
  breaks: true
})

const renderedContent = computed(() => {
  const content = props.content || ''
  if (!content.trim()) return '<span style="color: #909399;">思考中...</span>'
  try {
    return marked.parse(content)
  } catch (e) {
    console.error('Markdown parse error:', e)
    return content
  }
})

const formatTime = (timestamp: number) => {
  const date = new Date(timestamp)
  return date.toLocaleTimeString('zh-CN', { 
    hour: '2-digit', 
    minute: '2-digit' 
  })
}
</script>

<style scoped>
.message-item {
  display: flex;
  gap: 12px;
  padding: 16px 20px;
  animation: fadeIn 0.3s ease;
}

@keyframes fadeIn {
  from { opacity: 0; transform: translateY(10px); }
  to { opacity: 1; transform: translateY(0); }
}

.message-item.user {
  flex-direction: row-reverse;
}

.message-content {
  flex: 1;
  max-width: 80%;
}

.message-item.user .message-content {
  text-align: right;
}

.message-header {
  margin-bottom: 6px;
  display: flex;
  align-items: center;
  gap: 8px;
}

.message-item.user .message-header {
  justify-content: flex-end;
}

.role-name {
  font-size: 13px;
  font-weight: 500;
  color: #606266;
}

.timestamp {
  font-size: 12px;
  color: #909399;
}

.message-body {
  background: #f4f4f5;
  padding: 12px 16px;
  border-radius: 12px;
  text-align: left;
  position: relative;
}

.message-item.user .message-body {
  background: #ecf5ff;
  border: 1px solid #d9ecff;
}

.message-text {
  font-size: 14px;
  line-height: 1.6;
  color: #303133;
}

.message-text :deep(p) {
  margin: 0 0 8px;
}

.message-text :deep(p:last-child) {
  margin-bottom: 0;
}

.message-text :deep(code) {
  background: #f5f7fa;
  padding: 2px 6px;
  border-radius: 4px;
  font-family: 'Courier New', monospace;
  font-size: 13px;
}

.message-text :deep(pre) {
  background: #f5f7fa;
  padding: 12px;
  border-radius: 8px;
  overflow-x: auto;
  margin: 8px 0;
}

.message-text :deep(pre code) {
  background: none;
  padding: 0;
}

.streaming-indicator {
  display: inline-flex;
  gap: 4px;
  margin-bottom: 8px;
}

.dot {
  width: 8px;
  height: 8px;
  background: #409eff;
  border-radius: 50%;
  animation: bounce 1.4s infinite ease-in-out both;
}

.dot:nth-child(1) { animation-delay: -0.32s; }
.dot:nth-child(2) { animation-delay: -0.16s; }

@keyframes bounce {
  0%, 80%, 100% { transform: scale(0); }
  40% { transform: scale(1); }
}
</style>
