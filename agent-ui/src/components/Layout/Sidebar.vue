<template>
  <div class="sidebar">
    <div class="sidebar-header">
      <el-button type="primary" class="new-chat-btn" @click="createNewSession">
        <el-icon><Plus /></el-icon>
        新会话
      </el-button>
    </div>
    
    <div class="sidebar-content">
      <div v-if="sessionStore.loading" class="loading-state">
        <el-icon class="is-loading"><Loading /></el-icon>
        加载中...
      </div>
      
      <div v-else-if="sessionStore.sessionList.length === 0" class="empty-state">
        <el-empty description="暂无会话" :image-size="80" />
      </div>
      
      <div v-else class="session-list">
        <div
          v-for="session in sessionStore.sessionList"
          :key="session.sessionId"
          :class="['session-item', { active: session.sessionId === sessionStore.currentSessionId }]"
          @click="selectSession(session.sessionId)"
        >
          <el-icon class="session-icon"><ChatDotSquare /></el-icon>
          <div class="session-info">
            <div class="session-title">{{ session.title }}</div>
            <div class="session-meta">
              {{ session.messageCount }} 条消息 · {{ formatTime(session.updatedAt) }}
            </div>
          </div>
          <el-dropdown trigger="click" @command="handleCommand($event, session.sessionId)">
            <el-icon class="more-icon" @click.stop><MoreFilled /></el-icon>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="delete">
                  <el-icon><Delete /></el-icon> 删除
                </el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
      </div>
    </div>
    
    <div class="sidebar-footer">
      <div class="user-info">
        <el-avatar :size="32" icon="User" />
        <span>Agent Framework</span>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { onMounted } from 'vue'
import {
  Plus,
  Loading,
  ChatDotSquare,
  MoreFilled,
  Delete
} from '@element-plus/icons-vue'
import { useSessionStore } from '@/stores/session'
import { useChatStore } from '@/stores/chat'
import { ElMessageBox, ElMessage } from 'element-plus'

const sessionStore = useSessionStore()
const chatStore = useChatStore()

onMounted(() => {
  sessionStore.loadFromLocalStorage()
  sessionStore.fetchSessions()
})

const createNewSession = () => {
  const sessionId = sessionStore.createSession('新会话')
  sessionStore.selectSession(sessionId)
  chatStore.setSessionId(sessionId)
  chatStore.clearMessages()
}

const selectSession = (sessionId: string) => {
  sessionStore.selectSession(sessionId)
  chatStore.setSessionId(sessionId)
  // TODO: 加载会话历史
}

const handleCommand = async (command: string, sessionId: string) => {
  if (command === 'delete') {
    try {
      await ElMessageBox.confirm('确定要删除这个会话吗？', '提示', {
        confirmButtonText: '确定',
        cancelButtonText: '取消',
        type: 'warning'
      })
      await sessionStore.deleteSession(sessionId)
      if (sessionStore.currentSessionId === sessionId) {
        chatStore.clearMessages()
      }
      ElMessage.success('删除成功')
    } catch {
      // 取消删除
    }
  }
}

const formatTime = (time: string) => {
  const date = new Date(time)
  const now = new Date()
  const diff = now.getTime() - date.getTime()
  
  // 小于 1 分钟
  if (diff < 60000) return '刚刚'
  // 小于 1 小时
  if (diff < 3600000) return `${Math.floor(diff / 60000)} 分钟前`
  // 小于 24 小时
  if (diff < 86400000) return `${Math.floor(diff / 3600000)} 小时前`
  // 小于 7 天
  if (diff < 604800000) return `${Math.floor(diff / 86400000)} 天前`
  
  return date.toLocaleDateString('zh-CN')
}
</script>

<style scoped>
.sidebar {
  display: flex;
  flex-direction: column;
  height: 100%;
  background: #f5f7fa;
  border-right: 1px solid #e4e7ed;
}

.sidebar-header {
  padding: 16px;
  border-bottom: 1px solid #e4e7ed;
}

.new-chat-btn {
  width: 100%;
  justify-content: center;
}

.sidebar-content {
  flex: 1;
  overflow-y: auto;
  padding: 8px;
}

.loading-state {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  padding: 40px 0;
  color: #909399;
}

.empty-state {
  padding: 20px 0;
}

.session-list {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.session-item {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 12px;
  border-radius: 8px;
  cursor: pointer;
  transition: all 0.2s;
}

.session-item:hover {
  background: #e4e7ed;
}

.session-item.active {
  background: #ecf5ff;
  border: 1px solid #d9ecff;
}

.session-icon {
  font-size: 20px;
  color: #909399;
}

.session-item.active .session-icon {
  color: #409eff;
}

.session-info {
  flex: 1;
  min-width: 0;
}

.session-title {
  font-size: 14px;
  font-weight: 500;
  color: #303133;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.session-meta {
  font-size: 12px;
  color: #909399;
  margin-top: 4px;
}

.more-icon {
  padding: 4px;
  border-radius: 4px;
  color: #909399;
  opacity: 0;
  transition: all 0.2s;
}

.session-item:hover .more-icon {
  opacity: 1;
}

.more-icon:hover {
  background: #dcdfe6;
}

.sidebar-footer {
  padding: 12px 16px;
  border-top: 1px solid #e4e7ed;
}

.user-info {
  display: flex;
  align-items: center;
  gap: 12px;
  font-size: 14px;
  color: #606266;
}
</style>
