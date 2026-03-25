<template>
  <div class="reasoning-steps">
    <div class="steps-header" @click="expanded = !expanded">
      <el-icon><Lightning /></el-icon>
      <span>推理过程 ({{ steps.length }} 步)</span>
      <el-icon class="expand-icon" :class="{ expanded }"><ArrowDown /></el-icon>
    </div>
    
    <el-collapse-transition>
      <div v-show="expanded" class="steps-content">
        <el-timeline>
          <el-timeline-item
            v-for="step in processedSteps"
            :key="step.stepNumber"
            :type="getStepType(step)"
            :icon="getStepIcon(step)"
          >
            <div class="step-card">
              <div class="step-title">
                步骤 {{ step.stepNumber }}: {{ getStepTitle(step) }}
              </div>
              
              <!-- Thought -->
              <div v-if="step.thought" class="step-section">
                <div class="section-label">
                  <el-icon><ChatLineRound /></el-icon> 思考
                </div>
                <div class="section-content">{{ step.thought }}</div>
              </div>
              
              <!-- Action -->
              <div v-if="step.toolName" class="step-section">
                <div class="section-label">
                  <el-icon><Tools /></el-icon> 工具调用
                </div>
                <div class="section-content">
                  <div class="tool-name">{{ step.toolName }}</div>
                  <el-collapse v-if="step.toolParams">
                    <el-collapse-item title="参数">
                      <pre class="params-code">{{ formatParams(step.toolParams) }}</pre>
                    </el-collapse-item>
                  </el-collapse>
                </div>
              </div>
              
              <!-- Observation -->
              <div v-if="step.observation" class="step-section">
                <div class="section-label">
                  <el-icon><View /></el-icon> 观察结果
                </div>
                <div class="section-content result">{{ step.observation }}</div>
              </div>
              
              <!-- Status -->
              <div class="step-status" :class="step.status">
                <el-icon v-if="step.status === 'completed'"><CircleCheck /></el-icon>
                <el-icon v-else-if="step.status === 'error'"><CircleClose /></el-icon>
                <el-icon v-else><Loading /></el-icon>
                {{ getStatusText(step.status) }}
              </div>
            </div>
          </el-timeline-item>
        </el-timeline>
      </div>
    </el-collapse-transition>
  </div>
</template>

<script setup lang="ts">
import { ref, computed } from 'vue'
import {
  ArrowDown,
  ChatLineRound,
  Tools,
  View,
  CircleCheck,
  CircleClose,
  Loading,
  Cpu,
  Lightning
} from '@element-plus/icons-vue'
import type { ReActStepInfo } from '@/types/agent'

const props = defineProps<{
  steps: ReActStepInfo[]
}>()

const expanded = ref(true)

// 将步骤按 stepNumber 分组
const processedSteps = computed(() => {
  const groups = new Map<number, ReActStepInfo>()
  
  for (const step of props.steps) {
    const existing = groups.get(step.stepNumber)
    if (existing) {
      // 合并同一步骤的信息
      groups.set(step.stepNumber, { ...existing, ...step })
    } else {
      groups.set(step.stepNumber, step)
    }
  }
  
  return Array.from(groups.values()).sort((a, b) => a.stepNumber - b.stepNumber)
})

const getStepType = (step: ReActStepInfo) => {
  switch (step.status) {
    case 'completed': return 'success'
    case 'error': return 'danger'
    default: return 'primary'
  }
}

const getStepIcon = () => {
  return Cpu
}

const getStepTitle = (step: ReActStepInfo) => {
  if (step.toolName) return `调用 ${step.toolName}`
  if (step.thought) return '思考'
  return '处理中'
}

const getStatusText = (status: string) => {
  const map: Record<string, string> = {
    running: '执行中',
    completed: '已完成',
    error: '出错'
  }
  return map[status] || status
}

const formatParams = (params: string) => {
  try {
    return JSON.stringify(JSON.parse(params), null, 2)
  } catch {
    return params
  }
}
</script>

<style scoped>
.reasoning-steps {
  margin-top: 12px;
  background: #f5f7fa;
  border-radius: 8px;
  overflow: hidden;
}

.steps-header {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 10px 16px;
  cursor: pointer;
  font-size: 13px;
  color: #606266;
  transition: background 0.2s;
}

.steps-header:hover {
  background: #e4e7ed;
}

.expand-icon {
  margin-left: auto;
  transition: transform 0.3s;
}

.expand-icon.expanded {
  transform: rotate(180deg);
}

.steps-content {
  padding: 0 16px 16px;
}

.step-card {
  background: #fff;
  border-radius: 8px;
  padding: 12px;
  margin-bottom: 8px;
}

.step-title {
  font-weight: 500;
  color: #303133;
  margin-bottom: 10px;
}

.step-section {
  margin-bottom: 10px;
}

.step-section:last-child {
  margin-bottom: 0;
}

.section-label {
  font-size: 12px;
  color: #909399;
  margin-bottom: 6px;
  display: flex;
  align-items: center;
  gap: 4px;
}

.section-content {
  font-size: 13px;
  color: #606266;
  background: #f5f7fa;
  padding: 8px 12px;
  border-radius: 6px;
}

.section-content.result {
  background: #f0f9ff;
  color: #0369a1;
}

.tool-name {
  font-weight: 500;
  color: #409eff;
  margin-bottom: 4px;
}

.params-code {
  margin: 0;
  font-family: 'Courier New', monospace;
  font-size: 12px;
  background: #f5f7fa;
  padding: 8px;
  border-radius: 4px;
  overflow-x: auto;
}

.step-status {
  display: flex;
  align-items: center;
  gap: 4px;
  font-size: 12px;
  margin-top: 10px;
  padding-top: 10px;
  border-top: 1px dashed #e4e7ed;
}

.step-status.completed {
  color: #67c23a;
}

.step-status.error {
  color: #f56c6c;
}

.step-status.running {
  color: #409eff;
}
</style>
