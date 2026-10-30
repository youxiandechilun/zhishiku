<template>
  <div class="page">
    <div class="panel filter">
      <el-form :model="query" inline @submit.prevent>
        <el-form-item label="昵称">
          <el-input v-model="query.name" placeholder="输入昵称搜索" clearable style="width: 180px" @keyup.enter="search" />
        </el-form-item>
        <el-form-item label="登录状态">
          <el-select v-model="query.status" placeholder="全部" clearable style="width: 120px">
            <el-option v-for="o in options(accountStatus)" :key="o.value" :label="o.label" :value="o.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="是否启用">
          <el-select v-model="query.enabled" placeholder="全部" clearable style="width: 110px">
            <el-option label="已启用" :value="true" />
            <el-option label="已停用" :value="false" />
          </el-select>
        </el-form-item>
        <el-form-item label="添加时间">
          <el-date-picker
            v-model="dateRange"
            type="daterange"
            value-format="YYYY-MM-DD"
            range-separator="至"
            start-placeholder="开始日期"
            end-placeholder="结束日期"
            style="width: 250px"
          />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" icon="Search" @click="search">查询</el-button>
          <el-button icon="Refresh" @click="reset">重置</el-button>
        </el-form-item>
      </el-form>
    </div>

    <div class="panel">
      <div class="toolbar">
        <el-button type="primary" icon="Plus" @click="openLogin">扫码添加账号</el-button>
        <el-button icon="CircleCheck" plain :disabled="!selection.length" @click="setEnabled(true)">启用</el-button>
        <el-button icon="CircleClose" plain :disabled="!selection.length" @click="setEnabled(false)">停用</el-button>
        <el-button type="danger" icon="Delete" plain :disabled="!selection.length" @click="confirmRemove(accountApi.remove)">
          删除
        </el-button>
        <span class="muted">拉取视频时会在已启用且登录有效的账号之间轮流使用，均摊请求压力。建议使用小号。</span>
      </div>

      <el-table v-loading="loading" :data="rows" border @selection-change="onSelectionChange">
        <el-table-column type="selection" width="48" align="center" />
        <el-table-column label="账号" min-width="180">
          <template #default="{ row }">
            <div style="display: flex; align-items: center; gap: 10px">
              <el-avatar :size="36" :src="mediaUrl(row.avatar)">{{ row.name?.slice(0, 1) }}</el-avatar>
              <span>{{ row.name }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="登录状态" width="100" align="center">
          <template #default="{ row }"><DictTag :dict="accountStatus" :value="row.status" /></template>
        </el-table-column>
        <el-table-column label="启用" width="80" align="center">
          <template #default="{ row }">
            <el-switch :model-value="row.enabled" @change="(v) => toggle(row, v)" />
          </template>
        </el-table-column>
        <el-table-column prop="useCount" label="使用次数" width="90" align="center" />
        <el-table-column prop="lastUsedTime" label="最近使用" width="165" align="center" />
        <el-table-column prop="lastError" label="最近错误" min-width="200" show-overflow-tooltip />
        <el-table-column prop="createTime" label="添加时间" width="165" align="center" />
        <el-table-column label="操作" width="240" align="center" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" icon="Connection" :loading="checking === row.id" @click="check(row)">检测登录</el-button>
            <el-button link type="primary" icon="Refresh" @click="openLogin">重新扫码</el-button>
            <el-button link type="danger" icon="Delete" @click="confirmRemove(accountApi.remove, [row.id], `账号「${row.name}」`)">
              删除
            </el-button>
          </template>
        </el-table-column>
      </el-table>

      <Pagination v-model:page-num="query.pageNum" v-model:page-size="query.pageSize" :total="total" @change="load" />
    </div>

    <!-- 扫码登录 -->
    <el-dialog v-model="login.visible" title="扫码登录抖音" width="440px" align-center append-to-body :close-on-click-modal="false" @closed="closeLogin">
      <div class="login-box">
        <div class="qr">
          <img v-if="login.qr" :src="login.qr" alt="登录二维码" />
          <div v-else class="qr-placeholder">
            <el-icon class="spin" :size="28"><Loading /></el-icon>
            <span>正在获取二维码…</span>
          </div>
          <div v-if="['expired', 'failed', 'need_verify'].includes(login.status)" class="qr-mask" @click="startLogin">
            <el-icon :size="28"><RefreshRight /></el-icon>
            <span>点击刷新二维码</span>
          </div>
          <div v-if="login.status === 'success'" class="qr-mask success">
            <el-icon :size="36"><CircleCheckFilled /></el-icon>
          </div>
        </div>
        <el-alert :type="alertType" :title="login.message" :closable="false" show-icon />
        <el-checkbox v-model="login.showWindow" style="margin-top: 12px">显示浏览器窗口（推荐，便于手动完成拼图验证）</el-checkbox>
        <div class="form-tip">
          1. 抖音可能先弹出拼图验证，请在弹出的 Edge 窗口里手动拖动滑块完成；<br />
          2. 二维码出现后，打开抖音 App → 首页左上角「≡」→ 扫一扫；<br />
          3. 登录成功后窗口会自动关闭，登录信息只保存在本机。
        </div>
      </div>
      <template #footer>
        <el-button @click="login.visible = false">{{ login.status === 'success' ? '完成' : '关闭' }}</el-button>
        <el-button v-if="login.status !== 'success'" type="primary" icon="RefreshRight" @click="startLogin">刷新二维码</el-button>
        <el-button v-else type="primary" icon="Plus" @click="startLogin">继续添加</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onUnmounted, reactive, ref, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import { accountApi } from '@/api'
import { mediaUrl } from '@/utils/request'
import { accountStatus, options } from '@/utils/dict'
import { useTable } from '@/utils/useTable'
import Pagination from '@/components/Pagination.vue'
import DictTag from '@/components/DictTag.vue'

const { query, dateRange, rows, total, loading, selection, load, search, reset, onSelectionChange, confirmRemove } =
  useTable(accountApi.page, { name: '', status: '', enabled: undefined })
const checking = ref(null)

async function setEnabled(enabled) {
  await accountApi.setEnabled(selection.value.map((r) => r.id), enabled)
  ElMessage.success(enabled ? '已启用' : '已停用')
  load()
}

async function toggle(row, v) {
  await accountApi.setEnabled([row.id], v)
  row.enabled = v
}

async function check(row) {
  checking.value = row.id
  try {
    const r = await accountApi.check(row.id)
    ElMessage[r.status === 'valid' ? 'success' : 'warning'](r.status === 'valid' ? '登录有效' : '登录已失效，请重新扫码')
    load()
  } finally {
    checking.value = null
  }
}

// ---------- 扫码登录 ----------
// 抖音会对自动化浏览器弹拼图验证，默认显示窗口让用户手动完成
const login = reactive({ visible: false, sid: '', status: '', message: '', qr: '', showWindow: true })
let poll
const alertType = computed(
  () =>
    ({ success: 'success', scanned: 'success', failed: 'error', expired: 'warning', need_verify: 'warning', verifying: 'warning' })[
      login.status
    ] || 'info'
)

function openLogin() {
  login.visible = true
  startLogin()
}

async function startLogin() {
  stopPoll()
  if (login.sid) accountApi.cancelLogin(login.sid)
  Object.assign(login, { sid: '', status: 'starting', message: '正在打开抖音登录页，约需 5-10 秒…', qr: '' })
  const r = await accountApi.startLogin(login.showWindow)
  apply(r)
  poll = setInterval(async () => {
    try {
      apply(await accountApi.loginStatus(login.sid))
    } catch {
      stopPoll()
    }
  }, 2000)
}

function apply(r) {
  login.sid = r.sessionId
  login.status = r.status
  login.message = r.message
  if (r.qrImage) login.qr = r.qrImage
  if (['success', 'expired', 'failed', 'canceled', 'need_verify'].includes(r.status)) {
    stopPoll()
    if (r.status === 'success') {
      ElMessage.success(r.message)
      load()
    }
  }
}

function stopPoll() {
  clearInterval(poll)
  poll = null
}

function closeLogin() {
  stopPoll()
  if (login.sid && login.status !== 'success') accountApi.cancelLogin(login.sid)
  login.sid = ''
}

onMounted(load)
onUnmounted(closeLogin)
</script>

<style scoped>
.login-box {
  display: flex;
  flex-direction: column;
  align-items: center;
}
.qr {
  position: relative;
  width: 220px;
  height: 220px;
  margin-bottom: 16px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
  overflow: hidden;
  display: flex;
  align-items: center;
  justify-content: center;
}
.qr img {
  max-width: 100%;
  max-height: 100%;
}
.qr-placeholder,
.qr-mask {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  color: var(--el-text-color-secondary);
}
.qr-mask {
  position: absolute;
  inset: 0;
  justify-content: center;
  background: rgba(255, 255, 255, 0.92);
  cursor: pointer;
  color: var(--el-color-primary);
}
.qr-mask.success {
  color: var(--el-color-success);
  cursor: default;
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
