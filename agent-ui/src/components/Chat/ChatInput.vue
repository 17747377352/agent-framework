<template>
  <div class="chat-input-container">
    <div class="input-wrapper">
      <textarea
        ref="textareaRef"
        v-model="inputText"
        class="chat-textarea"
        placeholder="输入问题，按 Enter 发送，Shift+Enter 换行..."
        :disabled="isLoading"
        @keydown="handleKeydown"
        @input="autoResize"
        rows="1"
      />
      <el-button
        type="primary"
        class="send-btn"
        :disabled="!canSend"
        @click="send"
      >
        <el-icon v-if="isLoading"><Loading /></el-icon>
        <el-icon v-else><Promotion /></el-icon>
      </el-button>
    </div>
    <div class="quick-questions">
      <span class="label">快速问题:</span>
      <el-tag
        v-for="q in quickQuestions"
        :key="q"
        class="quick-tag"
        size="small"
        effect="plain"
        @click="inputText = q; send()"
      >
        {{ q }}
      </el-tag>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, nextTick } from 'vue'
import { Promotion, Loading } from '@element-plus/icons-vue'

const props = defineProps<{
  isLoading: boolean
}>()

const emit = defineEmits<{
  send: [message: string]
}>()

const inputText = ref('')
const textareaRef = ref<HTMLTextAreaElement>()

const quickQuestions = [
  '计算 123 + 456 等于多少？',
  '一个长方形长 10 米，宽 5 米，面积是多少？',
  '如果 3 个苹果 12 元，5 个苹果多少钱？'
]

const canSend = computed(() => inputText.value.trim() && !props.isLoading)

const handleKeydown = (e: KeyboardEvent) => {
  if (e.key === 'Enter' && !e.shiftKey) {
    e.preventDefault()
    send()
  }
}

const autoResize = () => {
  nextTick(() => {
    const textarea = textareaRef.value
    if (textarea) {
      textarea.style.height = 'auto'
      textarea.style.height = Math.min(textarea.scrollHeight, 200) + 'px'
    }
  })
}

const send = () => {
  const message = inputText.value.trim()
  if (!message || props.isLoading) return
  
  emit('send', message)
  inputText.value = ''
  
  // 重置高度
  nextTick(() => {
    const textarea = textareaRef.value
    if (textarea) {
      textarea.style.height = 'auto'
    }
  })
}
</script>

<style scoped>
.chat-input-container {
  padding: 16px 20px;
  background: #fff;
  border-top: 1px solid #e4e7ed;
}

.input-wrapper {
  display: flex;
  gap: 12px;
  align-items: flex-end;
}

.chat-textarea {
  flex: 1;
  min-height: 44px;
  max-height: 200px;
  padding: 10px 16px;
  border: 1px solid #dcdfe6;
  border-radius: 8px;
  resize: none;
  font-size: 14px;
  line-height: 1.5;
  transition: border-color 0.2s;
}

.chat-textarea:focus {
  outline: none;
  border-color: #409eff;
}

.chat-textarea:disabled {
  background: #f5f7fa;
  cursor: not-allowed;
}

.send-btn {
  height: 44px;
  width: 44px;
  padding: 0;
  border-radius: 8px;
}

.quick-questions {
  margin-top: 12px;
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.label {
  font-size: 12px;
  color: #909399;
}

.quick-tag {
  cursor: pointer;
  transition: all 0.2s;
}

.quick-tag:hover {
  color: #409eff;
  border-color: #409eff;
}
</style>
