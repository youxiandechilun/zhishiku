/** 将 CSS 缩放后的画面坐标映射到 [0,1]，由后端还原截图的裁剪偏移。 */
export function normalizedPoint(clientX, clientY, rect, clamp = false) {
  if (![clientX, clientY, rect.left, rect.top, rect.width, rect.height].every(Number.isFinite)
      || rect.width <= 0 || rect.height <= 0) return null
  const x = (clientX - rect.left) / rect.width
  const y = (clientY - rect.top) / rect.height
  if (!clamp && (x < 0 || y < 0 || x > 1 || y > 1)) return null
  return { x: Math.max(0, Math.min(1, x)), y: Math.max(0, Math.min(1, y)) }
}

/** 单个请求依次发送；相邻移动合并为用户最新位置，按下/释放从不被合并。 */
export function createLoginInputRelay(send, onError = () => {}, delay = 40) {
  let pending = [], timer, sending = false, disposed = false, sequence = 0
  function schedule() {
    if (!disposed && !sending && !timer && pending.length) timer = setTimeout(flush, delay)
  }
  async function flush() {
    clearTimeout(timer)
    timer = undefined
    if (disposed || sending) return
    sending = true
    try {
      while (!disposed && pending.length) {
        const viewId = pending[0].viewId
        const actions = []
        while (pending.length && pending[0].viewId === viewId && actions.length < 24) {
          actions.push(pending.shift().action)
        }
        await send({ viewId, sequence: ++sequence, actions })
      }
    } catch (error) {
      pending = []
      if (!disposed) onError(error)
    } finally {
      sending = false
      schedule()
    }
  }
  return {
    enqueue(viewId, action, immediate = false) {
      if (disposed || !Number.isInteger(viewId) || viewId <= 0) return
      const last = pending.at(-1)
      if (action.type === 'move' && last?.viewId === viewId && last.action.type === 'move') last.action = action
      else pending.push({ viewId, action })
      if (pending.length > 96) {
        pending = []
        onError(new Error('操作连接较慢，请稍候重新拖动'))
        return
      }
      if (immediate) void flush()
      else schedule()
    },
    flush,
    dispose() { disposed = true; pending = []; clearTimeout(timer) }
  }
}
