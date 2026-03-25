<template>
  <div class="config-panel">
    <el-form :model="config" label-position="top">
      <el-divider>基础配置</el-divider>
      
      <el-form-item label="Agent 名称">
        <el-input v-model="config.name" placeholder="Agent 名称" />
      </el-form-item>
      
      <el-form-item label="系统提示词">
        <el-input
          v-model="config.systemPrompt"
          type="textarea"
          :rows="4"
          placeholder="输入系统提示词..."
        />
      </el-form-item>
      
      <el-divider>模型配置</el-divider>
      
      <el-form-item label="模型">
        <el-select v-model="config.model" style="width: 100%">
          <el-option label="qwen-turbo" value="qwen-turbo" />
          <el-option label="qwen-plus" value="qwen-plus" />
          <el-option label="qwen-max" value="qwen-max" />
          <el-option label="qwen3.5-plus" value="qwen3.5-plus" />
        </el-select>
      </el-form-item>
      
      <el-form-item label="温度 ({{ config.temperature }})">
        <el-slider
          v-model="config.temperature"
          :min="0"
          :max="1"
          :step="0.1"
          show-stops
        />
      </el-form-item>
      
      <el-form-item label="最大 Token">
        <el-input-number v-model="config.maxTokens" :min="256" :max="8192" :step="256" />
      </el-form-item>
      
      <el-divider>推理配置</el-divider>
      
      <el-form-item label="推理模式">
        <el-radio-group v-model="config.reasoningMode">
          <el-radio-button label="react">ReAct</el-radio-button>
          <el-radio-button label="cot">CoT</el-radio-button>
        </el-radio-group>
      </el-form-item>
      
      <el-form-item label="最大步骤">
        <el-input-number v-model="config.maxSteps" :min="1" :max="50" />
      </el-form-item>
      
      <el-row :gutter="20">
        <el-col :span="8">
          <el-form-item>
            <el-checkbox v-model="config.reasoningEnabled">启用推理</el-checkbox>
          </el-form-item>
        </el-col>
        <el-col :span="8">
          <el-form-item>
            <el-checkbox v-model="config.toolsEnabled">启用工具</el-checkbox>
          </el-form-item>
        </el-col>
        <el-col :span="8">
          <el-form-item>
            <el-checkbox v-model="config.memoryEnabled">启用记忆</el-checkbox>
          </el-form-item>
        </el-col>
      </el-row>
      
      <el-divider>工具列表</el-divider>
      
      <div v-if="loadingTools" class="loading-tools">
        <el-icon class="is-loading"><Loading /></el-icon>
        加载工具...
      </div>
      
      <div v-else-if="tools.length === 0" class="empty-tools">
        <el-empty description="暂无工具" :image-size="60" />
      </div>
      
      <div v-else class="tools-list">
        <el-card v-for="tool in tools" :key="tool.name" class="tool-card" shadow="hover">
          <div class="tool-header">
            <el-tag size="small" effect="plain">{{ tool.category }}</el-tag>
            <span class="tool-name">{{ tool.name }}</span>
          </div>
          <p class="tool-desc">{{ tool.description }}</p>
        </el-card>
      </div>
    </el-form>
    
    <div class="config-actions">
      <el-button @click="resetConfig">重置</el-button>
      <el-button type="primary" @click="saveConfig">保存</el-button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { Loading } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import type { AgentConfig, ToolInfo } from '@/types/agent'
import { getConfig, getTools } from '@/api/agent'

const config = ref<AgentConfig>({
  name: 'Agent',
  systemPrompt: 'You are a helpful AI assistant.',
  maxSteps: 10,
  temperature: 0.3,
  maxTokens: 4096,
  memoryEnabled: true,
  toolsEnabled: true,
  reasoningEnabled: true,
  reasoningMode: 'react',
  model: 'qwen-turbo'
})

const tools = ref<ToolInfo[]>([])
const loadingTools = ref(false)

onMounted(async () => {
  // 加载配置
  const saved = localStorage.getItem('agent_config')
  if (saved) {
    try {
      config.value = { ...config.value, ...JSON.parse(saved) }
    } catch (e) {
      console.error('Failed to load config:', e)
    }
  }
  
  // 尝试从后端获取配置
  try {
    const serverConfig = await getConfig()
    config.value = { ...config.value, ...serverConfig }
  } catch (e) {
    console.warn('Failed to fetch config from server:', e)
  }
  
  // 加载工具列表
  loadingTools.value = true
  try {
    tools.value = await getTools()
  } catch (e) {
    console.warn('Failed to fetch tools:', e)
  } finally {
    loadingTools.value = false
  }
})

const saveConfig = () => {
  localStorage.setItem('agent_config', JSON.stringify(config.value))
  ElMessage.success('配置已保存')
}

const resetConfig = () => {
  config.value = {
    name: 'Agent',
    systemPrompt: 'You are a helpful AI assistant.',
    maxSteps: 10,
    temperature: 0.3,
    maxTokens: 4096,
    memoryEnabled: true,
    toolsEnabled: true,
    reasoningEnabled: true,
    reasoningMode: 'react',
    model: 'qwen-turbo'
  }
  ElMessage.info('配置已重置')
}
</script>

<style scoped>
.config-panel {
  max-height: 60vh;
  overflow-y: auto;
  padding-right: 16px;
}

.loading-tools,
.empty-tools {
  text-align: center;
  padding: 20px;
  color: #909399;
}

.tools-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.tool-card {
  border-radius: 8px;
}

.tool-card :deep(.el-card__body) {
  padding: 12px;
}

.tool-header {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 8px;
}

.tool-name {
  font-weight: 500;
  color: #303133;
}

.tool-desc {
  margin: 0;
  font-size: 13px;
  color: #606266;
  line-height: 1.5;
}

.config-actions {
  display: flex;
  justify-content: flex-end;
  gap: 12px;
  margin-top: 24px;
  padding-top: 16px;
  border-top: 1px solid #e4e7ed;
}
</style>
