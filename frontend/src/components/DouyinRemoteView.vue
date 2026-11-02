<template>
  <section class="remote-login" aria-label="抖音登录页面">
    <div class="remote-toolbar">
      <span><i :class="{ disconnected: !connected }" />{{ connected ? '画面已连接' : '正在重新连接画面…' }}</span>
      <div>
        <el-button size="small" @click="sendKey('Tab')" :disabled="!frame || !connected">切换焦点</el-button>
        <el-button size="small" @click="sendKey('Enter')" :disabled="!frame || !connected">确认</el-button>
      </div>
    </div>
    <div ref="surface" class="remote-surface" tabindex="0" role="application"
      aria-label="可操作的登录画面，支持鼠标和触屏拖动，也可按 Tab、方向键和 Enter"
      @pointerdown="pointerDown" @pointermove="pointerMove" @pointerup="pointerUp"
      @pointercancel="releasePointer" @lostpointercapture="releasePointer" @keydown="keyDown">
      <img v-if="frame" ref="picture" :src="frame.image" :style="{ maxWidth: Math.max(360, frame.width) + 'px' }" alt="当前抖音登录画面，直接在画面中手动完成验证"
        draggable="false" @dragstart.prevent />
      <div v-else class="remote-loading"><el-icon class="is-loading"><Loading /></el-icon>正在连接登录画面…</div>
    </div>
    <p class="remote-hint">直接点击或拖动画面中的控件，手机可用手指操作。所有验证步骤均由你手动完成。</p>
    <el-alert v-if="errorMessage" :title="errorMessage" type="warning" :closable="false" show-icon />
  </section>
</template>

<script setup>
import { onMounted, onBeforeUnmount, ref } from 'vue'
import { accountApi } from '@/api'
import { normalizedPoint, createLoginInputRelay } from '@/utils/loginRemote'

const props = defineProps({ sessionId: { type: String, required: true } })
const surface = ref(), picture = ref(), frame = ref(null), connected = ref(true), errorMessage = ref('')
let stopped = false, timer, pointer = null
const relay = createLoginInputRelay(
  (input) => accountApi.loginInput(props.sessionId, input),
  (error) => { pointer = null; errorMessage.value = error.message || '操作未送达，请在画面恢复后重新拖动' }
)

async function pollFrame() {
  if (stopped) return
  try {
    const next = await accountApi.loginFrame(props.sessionId)
    if (stopped) return
    if (next?.image && next.version > (frame.value?.version || 0)) {
      await new Promise((resolve, reject) => {
        const image = new Image()
        image.onload = resolve
        image.onerror = () => reject(new Error('登录画面加载失败，正在重新获取'))
        image.src = next.image
      })
      if (stopped) return
      frame.value = next
      errorMessage.value = next.message || ''
    }
    connected.value = true
  } catch (error) {
    if (!stopped) {
      releasePointer()
      connected.value = false
      errorMessage.value = error.message || '画面连接中断，正在重连'
    }
  } finally {
    if (!stopped) timer = setTimeout(pollFrame, connected.value ? 300 : 1200)
  }
}

function point(event, clamp = false) {
  return picture.value ? normalizedPoint(event.clientX, event.clientY, picture.value.getBoundingClientRect(), clamp) : null
}
function pointerDown(event) {
  if (!frame.value || !connected.value || pointer || event.button !== 0 || !event.isPrimary) return
  const position = point(event)
  if (!position) return
  event.preventDefault()
  surface.value.focus({ preventScroll: true })
  pointer = { id: event.pointerId, viewId: frame.value.viewId, ...position }
  surface.value.setPointerCapture(event.pointerId)
  relay.enqueue(pointer.viewId, { type: 'down', ...position }, true)
}
function pointerMove(event) {
  if (!pointer || pointer.id !== event.pointerId) return
  const position = point(event, true)
  if (!position) return
  event.preventDefault()
  Object.assign(pointer, position)
  relay.enqueue(pointer.viewId, { type: 'move', ...position })
}
function pointerUp(event) {
  if (!pointer || pointer.id !== event.pointerId) return
  const position = point(event, true)
  if (position) Object.assign(pointer, position)
  releasePointer()
}
function releasePointer() {
  if (!pointer) return
  const last = pointer
  pointer = null
  relay.enqueue(last.viewId, { type: 'up', x: last.x, y: last.y }, true)
  if (surface.value?.hasPointerCapture(last.id)) surface.value.releasePointerCapture(last.id)
}
function sendKey(key) {
  if (frame.value && connected.value) relay.enqueue(frame.value.viewId, { type: 'key', key }, true)
}
function keyDown(event) {
  if (event.ctrlKey || event.metaKey || event.altKey) return
  const key = event.key === ' ' ? 'Space' : event.key
  if (!['Tab', 'Enter', 'Escape', 'Space', 'Backspace', 'ArrowLeft', 'ArrowRight', 'ArrowUp', 'ArrowDown', 'Home', 'End'].includes(key)) return
  event.preventDefault()
  event.stopPropagation()
  sendKey(key)
}
function pageHidden() { if (document.hidden) releasePointer() }
onMounted(() => {
  void pollFrame()
  window.addEventListener('blur', releasePointer)
  document.addEventListener('visibilitychange', pageHidden)
})
onBeforeUnmount(() => {
  releasePointer()
  stopped = true
  clearTimeout(timer)
  relay.dispose()
  window.removeEventListener('blur', releasePointer)
  document.removeEventListener('visibilitychange', pageHidden)
})
</script>

<style scoped>
.remote-login { width: 100%; min-width: 0; }
.remote-toolbar { display: flex; align-items: center; justify-content: space-between; gap: 12px; margin-bottom: 10px; font-size: 13px; color: #606266; }
.remote-toolbar i { display: inline-block; width: 7px; height: 7px; margin-right: 6px; border-radius: 50%; background: #49a975; }
.remote-toolbar i.disconnected { background: #d99a30; }
.remote-surface { display: flex; justify-content: center; width: 100%; overflow: hidden; border: 1px solid #e3e5e8; border-radius: 8px; background: #f8f9fb; touch-action: none; user-select: none; cursor: default; }
.remote-surface:focus-visible { outline: 2px solid var(--el-color-primary); outline-offset: 2px; }
.remote-surface img { display: block; width: 100%; height: auto; touch-action: none; -webkit-user-drag: none; }
.remote-loading { min-height: 240px; display: flex; align-items: center; justify-content: center; gap: 10px; color: #909399; }
.remote-hint { margin: 10px 0 0; color: #858991; font-size: 12px; line-height: 1.6; }
.remote-login .el-alert { margin-top: 10px; }
@media (max-width: 540px) { .remote-toolbar { align-items: flex-start; flex-direction: column; gap: 8px; } }
</style>
