<template>
  <el-container class="layout">
    <el-aside :width="collapsed ? '64px' : '220px'" class="aside">
      <div class="logo">
        <el-icon :size="22"><MagicStick /></el-icon>
        <span v-show="!collapsed">博主蒸馏知识库</span>
      </div>
      <el-scrollbar>
        <el-menu
          :default-active="activeMenu"
          :default-openeds="menus.filter((g) => g.children).map((g) => g.title)"
          :collapse="collapsed"
          router
          background-color="#1f2d3d"
          text-color="#bfcbd9"
          active-text-color="#409eff"
        >
          <template v-for="group in menus" :key="group.title">
          <el-menu-item v-if="group.path" :index="group.path" :aria-label="group.title">
            <el-icon><component :is="group.icon" /></el-icon>
            <template #title>{{ group.title }}</template>
          </el-menu-item>
          <el-sub-menu v-else :index="group.title">
            <template #title>
              <el-icon><component :is="group.icon" /></el-icon>
              <span>{{ group.title }}</span>
            </template>
            <el-menu-item v-for="m in group.children.filter((c) => !c.hidden)" :key="m.path" :index="m.path" :aria-label="m.title">
              <el-icon><component :is="m.icon" /></el-icon>
              <template #title>{{ m.title }}</template>
            </el-menu-item>
          </el-sub-menu>
          </template>
        </el-menu>
      </el-scrollbar>
    </el-aside>

    <el-container>
      <el-header class="header">
        <button class="fold" :aria-label="collapsed ? '展开导航栏' : '收起导航栏'" @click="collapsed = !collapsed"><el-icon><Expand v-if="collapsed" /><Fold v-else /></el-icon></button>
        <el-breadcrumb separator="/">
          <el-breadcrumb-item v-if="route.meta.group">{{ route.meta.group }}</el-breadcrumb-item>
          <el-breadcrumb-item>{{ route.meta.title }}</el-breadcrumb-item>
        </el-breadcrumb>
        <div class="spacer" />
        <el-badge :value="running" :hidden="!running" type="primary">
          <el-button text @click="router.push('/tasks')">
            <el-icon><Loading v-if="running" class="spin" /><List v-else /></el-icon>
            <span>{{ running ? '任务进行中' : '任务管理' }}</span>
          </el-button>
        </el-badge>
      </el-header>
      <el-main class="main">
        <router-view :key="route.fullPath" />
      </el-main>
    </el-container>
  </el-container>
</template>

<script setup>
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { menus } from '@/router'
import { taskApi } from '@/api'

const route = useRoute()
const router = useRouter()
const collapsed = ref(window.innerWidth < 800)
const running = ref(0)

// 详情页高亮其所属的列表菜单
const activeMenu = computed(() => {
  if (route.path.startsWith('/creators/')) return '/creators'
  if (route.path.startsWith('/skills/')) return '/skills'
  return route.path
})

async function refreshStatus() {
  try {
    const s = await taskApi.stats()
    running.value = (s.running || 0) + (s.pending || 0)
  } catch {
    // 后端未启动时静默
  }
}

let timer
onMounted(() => {
  refreshStatus()
  timer = setInterval(refreshStatus, 5000)
})
onUnmounted(() => clearInterval(timer))
</script>

<style scoped>
.layout {
  height: 100%;
}
.aside {
  background: #1f2d3d;
  transition: width 0.2s;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}
.logo {
  height: 56px;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  color: #fff;
  font-weight: 600;
  font-size: 16px;
  white-space: nowrap;
}
.aside :deep(.el-menu) {
  border-right: none;
}
.aside :deep(.el-menu-item.is-active) {
  background: #263445 !important;
}
.header {
  display: flex;
  align-items: center;
  gap: 16px;
  background: #fff;
  height: 56px;
  border-bottom: 1px solid var(--el-border-color-lighter);
}
.fold {
  cursor: pointer;
  font-size: 20px;
  width: 28px;
  height: 28px;
  padding: 0;
  display: grid;
  place-items: center;
  border: 0;
  background: transparent;
  color: inherit;
  flex-shrink: 0;
}
.spacer {
  flex: 1;
}
.main {
  padding: 16px;
}
.spin {
  animation: spin 1.2s linear infinite;
}
@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}
</style>
