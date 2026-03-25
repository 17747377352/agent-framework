<template>
  <header class="header">
    <div class="header-left">
      <el-icon class="logo-icon"><Cpu /></el-icon>
      <span class="title">Agent Framework</span>
    </div>
    <div class="header-right">
      <el-tooltip content="设置" placement="bottom">
        <el-button circle @click="showSettings = true">
          <el-icon><Setting /></el-icon>
        </el-button>
      </el-tooltip>
      <el-tooltip content="GitHub" placement="bottom">
        <el-button circle @click="openGithub">
          <el-icon><Link /></el-icon>
        </el-button>
      </el-tooltip>
    </div>
  </header>
  
  <!-- 设置对话框 -->
  <el-dialog
    v-model="showSettings"
    title="设置"
    width="600px"
    destroy-on-close
  >
    <ConfigPanel />
  </el-dialog>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { Cpu, Setting, Link } from '@element-plus/icons-vue'
import ConfigPanel from '@/components/Config/ConfigPanel.vue'

const showSettings = ref(false)

const openGithub = () => {
  window.open('https://github.com/17747377352/agent-framework', '_blank')
}
</script>

<style scoped>
.header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  height: 60px;
  padding: 0 24px;
  background: #fff;
  border-bottom: 1px solid #e4e7ed;
}

.header-left {
  display: flex;
  align-items: center;
  gap: 12px;
}

.logo-icon {
  font-size: 28px;
  color: #409eff;
}

.title {
  font-size: 18px;
  font-weight: 600;
  color: #303133;
}

.header-right {
  display: flex;
  align-items: center;
  gap: 8px;
}
</style>
