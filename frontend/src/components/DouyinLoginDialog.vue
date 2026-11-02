<template>
  <el-dialog v-model="visible" :title="login.status === 'verifying' ? '完成抖音安全验证' : '扫码登录抖音'"
    :width="login.status === 'verifying' ? 'min(620px, calc(100vw - 32px))' : remoteVisible ? 'min(960px, calc(100vw - 32px))' : '460px'" align-center append-to-body
    :close-on-click-modal="false" :close-on-press-escape="false">
    <div class="douyin-login-box">
      <template v-if="!remoteVisible || finished">
        <div class="login-qr">
          <img v-if="login.qr && !finished" :src="login.qr" alt="抖音登录二维码" />
          <div v-else-if="login.status === 'success'" class="login-complete"><el-icon><CircleCheckFilled /></el-icon>登录成功</div>
          <div v-else class="login-placeholder">
            <el-icon v-if="!finished" class="is-loading"><Loading /></el-icon>
            <el-icon v-else><RefreshRight /></el-icon>
            <span>{{ finished ? '请刷新二维码' : '正在获取二维码…' }}</span>
          </div>
        </div>
      </template>
      <el-alert :type="alertType" :title="login.message" :closable="false" show-icon />
      <DouyinRemoteView v-if="remoteVisible && !finished && login.sid" :key="login.sid" :session-id="login.sid" />
      <div v-if="!finished" class="login-instructions">
        <span v-if="login.status === 'verifying'">请在上方画面中手动完成验证。完成后会自动显示二维码，当前登录会话会继续保留。</span>
        <span v-else>使用抖音 App 扫码，并在手机上确认。登录信息保存在运行本项目的机器上，本地和服务器使用方式相同。</span>
      </div>
      <el-button v-if="login.interactive && !finished && login.status !== 'verifying'" link type="primary"
        @click="manualView = !manualView">{{ remoteVisible ? '返回二维码' : '展开登录页面，手动操作' }}</el-button>
      <p v-if="connectionError" class="login-error">{{ connectionError }}</p>
    </div>
    <template #footer>
      <el-button @click="visible = false">{{ login.status === 'success' ? '完成' : '关闭' }}</el-button>
      <el-button v-if="login.status !== 'success'" type="primary" icon="RefreshRight" :loading="starting" @click="startLogin">刷新二维码</el-button>
      <el-button v-else type="primary" icon="Plus" @click="startLogin">继续添加</el-button>
    </template>
  </el-dialog>
</template>

<script setup>
import { computed, onBeforeUnmount, reactive, ref, watch } from 'vue'
import { accountApi } from '@/api'
import DouyinRemoteView from './DouyinRemoteView.vue'

const props = defineProps({ modelValue: Boolean })
const emit = defineEmits(['update:modelValue', 'success'])
const visible = computed({ get: () => props.modelValue, set: (value) => emit('update:modelValue', value) })
const login = reactive({ sid: '', status: '', message: '', qr: '', interactive: false })
const manualView = ref(false), starting = ref(false), connectionError = ref('')
const finished = computed(() => ['success', 'failed', 'expired', 'canceled'].includes(login.status))
const remoteVisible = computed(() => manualView.value || login.status === 'verifying')
const alertType = computed(() => ({ success: 'success', scanned: 'success', failed: 'error', expired: 'warning', verifying: 'warning' })[login.status] || 'info')
let generation = 0, timer

function apply(result) {
  login.sid = result.sessionId
  login.status = result.status
  login.message = result.message
  login.qr = result.qrImage || ''
  login.interactive = result.interactive
  if (result.status === 'success') emit('success')
}
async function poll(currentGeneration, sid) {
  if (!visible.value || generation !== currentGeneration) return
  try {
    const result = await accountApi.loginStatus(sid)
    if (!visible.value || generation !== currentGeneration) return
    apply(result)
    connectionError.value = ''
    if (finished.value) return
  } catch (error) {
    if (generation !== currentGeneration) return
    if (error.message?.includes('会话不存在') || error.message?.includes('会话已结束')) {
      Object.assign(login, { status: 'expired', message: '登录会话已结束，请刷新二维码重新登录', qr: '', interactive: false })
      return
    }
    connectionError.value = '连接暂时中断，正在重新检查登录状态…'
  }
  if (visible.value && generation === currentGeneration) timer = setTimeout(() => poll(currentGeneration, sid), 1000)
}
async function startLogin() {
  const currentGeneration = ++generation
  clearTimeout(timer)
  const previousSid = login.sid
  Object.assign(login, { sid: '', status: 'starting', message: '正在准备登录二维码…', qr: '', interactive: false })
  manualView.value = false
  connectionError.value = ''
  starting.value = true
  try {
    if (previousSid) await accountApi.cancelLogin(previousSid).catch(() => {})
    if (!visible.value || generation !== currentGeneration) return
    let result
    for (let attempt = 0; attempt < 20; attempt++) {
      if (!visible.value || generation !== currentGeneration) return
      try { result = await accountApi.startLogin(); break }
      catch (error) {
        if (!error.message?.includes('正在关闭') || attempt === 19) throw error
        login.message = '正在关闭上一次登录会话，请稍候…'
        await new Promise((resolve) => setTimeout(resolve, 500))
      }
    }
    if (!visible.value || generation !== currentGeneration) {
      void accountApi.cancelLogin(result.sessionId).catch(() => {})
      return
    }
    apply(result)
    timer = setTimeout(() => poll(currentGeneration, result.sessionId), 600)
  } catch (error) {
    if (generation === currentGeneration) Object.assign(login, { status: 'failed', message: error.message || '无法创建登录会话，请刷新重试' })
  } finally {
    if (generation === currentGeneration) starting.value = false
  }
}
function closeLogin() {
  ++generation
  clearTimeout(timer)
  const sid = login.sid
  login.sid = ''
  if (sid && login.status !== 'success') void accountApi.cancelLogin(sid).catch(() => {})
}
watch(() => props.modelValue, (value) => { if (value) void startLogin(); else closeLogin() }, { immediate: true })
onBeforeUnmount(closeLogin)
</script>

<style scoped>
.douyin-login-box { display: flex; flex-direction: column; align-items: center; gap: 16px; }
.login-qr { display: flex; align-items: center; justify-content: center; width: 220px; min-height: 220px; border: 1px solid #e8eaed; border-radius: 10px; overflow: hidden; }
.login-qr img { display: block; max-width: 100%; max-height: 260px; }
.login-placeholder, .login-complete { display: flex; flex-direction: column; align-items: center; gap: 12px; font-size: 14px; color: #909399; }
.login-placeholder .el-icon { font-size: 28px; }
.login-complete { color: #4b9d70; }
.login-complete .el-icon { font-size: 44px; }
.login-instructions { width: 100%; font-size: 13px; line-height: 1.7; color: #737780; }
.login-error { margin: 0; font-size: 13px; color: #b27b28; }
</style>
