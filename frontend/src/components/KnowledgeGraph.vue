<template>
  <div ref="host" class="knowledge-graph">
    <svg ref="surface" class="graph-surface" :viewBox="'0 0 ' + size.width + ' ' + size.height" tabindex="0" role="group"
      :aria-label="'知识图谱，' + graph.nodes.length + ' 个节点，' + graph.edges.length + ' 条连线。方向键移动画布，加减键缩放，Home 键适应画布。'"
      @pointerdown="pointerDown" @pointermove="pointerMove" @pointerup="pointerUp" @pointercancel="pointerCancel" @pointerleave="clearHover" @wheel.prevent="onWheel" @keydown="keyboard">
      <defs><marker id="knowledge-link-arrow" viewBox="0 -4 8 8" refX="16" refY="0" markerWidth="5" markerHeight="5" orient="auto"><path d="M0,-4L8,0L0,4" fill="#bdbdbd" /></marker></defs>
      <g :transform="'translate(' + view.x + ',' + view.y + ') scale(' + view.scale + ')'">
        <g class="graph-links" aria-hidden="true"><line v-for="link in links" :key="link.id" :x1="link.source.x" :y1="link.source.y" :x2="link.target.x" :y2="link.target.y" :class="{ 'is-highlighted': connectedLink(link), 'is-dimmed': emphasisKey && !connectedLink(link) }" :stroke-width="settings.lineWidth" vector-effect="non-scaling-stroke" :marker-end="settings.arrows ? 'url(#knowledge-link-arrow)' : undefined" /></g>
        <g v-for="node in points" :key="node.key" class="graph-node" :class="{ 'is-emphasized': node.key === emphasisKey, 'is-dimmed': emphasisKey && !neighbours.has(node.key) }" :transform="'translate(' + node.x + ',' + node.y + ')'" :data-node-key="node.key" role="button" tabindex="0" :aria-label="'打开文档：' + node.title" @pointerenter="hoveredKey = node.key" @focus="focusedKey = node.key" @blur="focusedKey = ''" @keydown.enter.stop="$emit('open', node.key)" @keydown.space.stop.prevent="$emit('open', node.key)">
          <title>{{ node.title }}</title><circle class="graph-node-hit" :r="Math.max(14 / view.scale, nodeRadius(node) + 5)" /><circle class="graph-node-dot" :r="nodeRadius(node)" :fill="nodeColor(node)" />
        </g>
        <g class="graph-labels" aria-hidden="true"><text v-for="label in labels" :key="label.key" :x="label.x" :y="label.y" :font-size="12 / view.scale" :class="{ 'is-emphasized': label.key === emphasisKey, 'is-dimmed': emphasisKey && !neighbours.has(label.key) }">{{ label.text }}</text></g>
      </g>
    </svg>
    <div class="graph-actions"><button aria-label="适应画布" title="适应画布 · Home" @click="fit"><Maximize /></button><button aria-label="恢复图谱默认设置" title="恢复默认" @click="restoreDefaults"><RotateCcw /></button><button :aria-expanded="settingsOpen" :aria-label="settingsOpen ? '关闭图谱设置' : '打开图谱设置'" title="图谱设置" :class="{ active: settingsOpen }" @click="settingsOpen = !settingsOpen"><SlidersHorizontal /></button></div>
    <aside v-if="settingsOpen" class="graph-settings" aria-label="图谱设置">
      <div class="graph-settings-scroll">
        <details open><summary><ChevronRight />筛选</summary><div class="graph-setting-content">
          <div class="graph-search"><Search /><input v-model="filter" aria-label="筛选图谱中的笔记" placeholder="搜索文件…" /><button v-if="filter" aria-label="清空图谱筛选" @click="filter = ''"><X /></button></div>
          <label class="graph-switch-row"><span>索引文档</span><input :checked="settings.directories || directoryFocus" :disabled="directoryFocus" type="checkbox" @change="settings.directories = $event.target.checked" /></label>
          <label class="graph-switch-row"><span>继承的来源链接</span><input v-model="settings.inherited" type="checkbox" /></label>
          <label class="graph-switch-row"><span>孤立节点</span><input v-model="settings.orphans" type="checkbox" /></label>
        </div></details>
        <details><summary><ChevronRight />分组</summary><div class="graph-setting-content">
          <div v-for="group in groups" :key="group.id" class="graph-group-row"><input v-model="group.color" type="color" aria-label="分组颜色" /><input v-model="group.query" aria-label="分组关键词" placeholder="输入关键词…" /><button aria-label="删除分组" @click="groups = groups.filter(g => g.id !== group.id)"><X /></button></div>
          <button class="graph-add-group" @click="addGroup"><Plus />新建分组</button>
        </div></details>
        <details><summary><ChevronRight />显示</summary><div class="graph-setting-content">
          <label class="graph-switch-row"><span>箭头</span><input v-model="settings.arrows" type="checkbox" /></label>
          <label class="graph-range-row"><span>文本显示阈值</span><input v-model.number="settings.labelFade" aria-label="文本显示阈值" type="range" min="0" max="1.5" step="0.05" /></label>
          <label class="graph-range-row"><span>节点大小</span><input v-model.number="settings.nodeSize" aria-label="节点大小" type="range" min="2" max="10" step="0.5" /></label>
          <label class="graph-range-row"><span>连线粗细</span><input v-model.number="settings.lineWidth" aria-label="连线粗细" type="range" min="0.5" max="3" step="0.25" /></label>
        </div></details>
        <details><summary><ChevronRight />引力</summary><div class="graph-setting-content">
          <label class="graph-range-row"><span>向心力</span><input v-model.number="settings.center" aria-label="向心力" type="range" min="0.005" max="0.1" step="0.005" /></label>
          <label class="graph-range-row"><span>排斥力</span><input v-model.number="settings.repulsion" aria-label="排斥力" type="range" min="200" max="3200" step="100" /></label>
          <label class="graph-range-row"><span>连线强度</span><input v-model.number="settings.linkStrength" aria-label="连线强度" type="range" min="0.05" max="1" step="0.05" /></label>
          <label class="graph-range-row"><span>连线长度</span><input v-model.number="settings.distance" aria-label="连线长度" type="range" min="80" max="320" step="10" /></label>
        </div></details>
      </div>
    </aside>
    <div v-if="hoveredNode && !pointer" class="graph-tooltip" :style="tooltipStyle">{{ hoveredNode.title }}</div>
    <span v-if="graph.totalNodes > 300" class="graph-limit">显示前 300 篇文档，请搜索缩小范围</span>
    <div v-if="!graph.nodes.length" class="graph-empty"><Network /><p>没有符合条件的笔记</p><span>调整筛选条件，或完成视频分析后再来看看。</span></div>
  </div>
</template>

<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, shallowRef, triggerRef, watch } from 'vue'
import { forceCollide, forceLink, forceManyBody, forceSimulation, forceX, forceY } from 'd3-force'
import { Network, ChevronRight, Search, X, Plus, Maximize, RotateCcw, SlidersHorizontal } from '@lucide/vue'
import { projectKnowledgeGraph } from '@/utils/knowledgeGraph'
const props = defineProps({ nodes: { type: Array, default: () => [] }, edges: { type: Array, default: () => [] }, activeKey: String, focusKey: String })
const emit = defineEmits(['open', 'stats'])
const defaults = { directories: false, inherited: false, orphans: true, arrows: false, labelFade: 0.4, nodeSize: 4, lineWidth: 1, center: 0.02, repulsion: 1200, linkStrength: 0.35, distance: 180 }
const groups = ref([])
let groupId = 0
function addGroup() { groups.value.push({ id: ++groupId, color: ['#7852ee', '#08b94e', '#086ddd', '#ec7500'][groups.value.length % 4], query: '' }) }
const host = ref(), surface = ref(), points = shallowRef([]), links = shallowRef([])
const settings = reactive({ ...defaults }), settingsOpen = ref(window.innerWidth >= 1000), filter = ref('')
const size = reactive({ width: 1, height: 1 }), view = reactive({ x: 0, y: 0, scale: 1 })
const hoveredKey = ref(''), focusedKey = ref(''), pointer = shallowRef(null)
const directoryFocus = computed(() => props.nodes.some(n => n.key === props.focusKey && !['skill', 'analysis', 'note'].includes(n.kind)))
const graph = computed(() => projectKnowledgeGraph(props.nodes, props.edges, { includeDirectories: settings.directories, includeInherited: settings.inherited, showOrphans: settings.orphans, query: filter.value, focusKey: props.focusKey }))
const emphasisKey = computed(() => hoveredKey.value || focusedKey.value)
const neighbours = computed(() => new Set([emphasisKey.value, ...graph.value.edges.filter(e => e.source === emphasisKey.value || e.target === emphasisKey.value).flatMap(e => [e.source, e.target])]))
const hoveredNode = computed(() => points.value.find(n => n.key === hoveredKey.value))
const tooltipStyle = computed(() => {
  const node = hoveredNode.value
  if (!node) return {}
  return { left: `${Math.min(size.width - 260, Math.max(12, node.x * view.scale + view.x + 18))}px`, top: `${Math.max(64, Math.min(size.height - 100, node.y * view.scale + view.y - 65))}px` }
})
let simulation, observer, verticalLayout = false
function nodeRadius(node) { return Math.max(2.5 / view.scale, settings.nodeSize + Math.min(3, Math.sqrt(node.degree || 0) * 0.65)) }
function nodeColor(node) { const group = groups.value.find(g => g.query.trim() && `${node.title} ${node.path} ${(node.tags || []).join(' ')}`.toLocaleLowerCase().includes(g.query.trim().toLocaleLowerCase())); return node.key === emphasisKey.value || node.key === props.focusKey ? '#7852ee' : group?.color || '#707070' }
function connectedLink(link) { return emphasisKey.value && (link.source.key === emphasisKey.value || link.target.key === emphasisKey.value) }
function initialize(preserve = true) {
  if (!host.value) return
  simulation?.stop(); hoveredKey.value = ''; focusedKey.value = ''
  const previous = new Map(preserve ? points.value.map(p => [p.key, p]) : []), degree = new Map()
  for (const e of graph.value.edges) {
    degree.set(e.source, (degree.get(e.source) || 0) + 1); degree.set(e.target, (degree.get(e.target) || 0) + 1)
  }
  points.value = graph.value.nodes.map((node, i) => {
    const old = previous.get(node.key), angle = i * Math.PI * (3 - Math.sqrt(5)), radius = 65 * Math.sqrt(i + 0.5)
    return { ...node, degree: degree.get(node.key) || 0, x: old?.x ?? Math.cos(angle) * radius, y: old?.y ?? Math.sin(angle) * radius }
  })
  links.value = graph.value.edges.map((e, i) => ({ ...e, types: [...e.types], id: `${e.source}:${e.target}:${i}` }))
  // D3 receives copies: it mutates nodes and replaces link keys with node objects.
  simulation = forceSimulation(points.value).stop().alphaDecay(0.035).velocityDecay(0.45)
    .force('link', forceLink(links.value).id(n => n.key).distance(settings.distance).strength(settings.linkStrength))
    .force('charge', forceManyBody().strength(-settings.repulsion).distanceMax(1400))
    .force('collide', forceCollide(48).iterations(2))
    .force('x', forceX(0).strength(settings.center * (verticalLayout ? 8 : 1)))
    .force('y', forceY(0).strength(settings.center * (verticalLayout ? 0.45 : 1))).on('tick', () => { triggerRef(points); triggerRef(links) })
  simulation.tick(240); triggerRef(points); triggerRef(links); fit()
}
function graphBounds() {
  const right = settingsOpen.value && size.width > 660 ? 262 : 28
  return { left: 28, top: 50, right: Math.max(150, size.width - right), bottom: Math.max(150, size.height - 45) }
}
function fit() {
  const bounds = graphBounds(), xs = points.value.map(p => p.x), ys = points.value.map(p => p.y)
  const minX = xs.length ? Math.min(...xs) : 0, maxX = xs.length ? Math.max(...xs) : 0, minY = ys.length ? Math.min(...ys) : 0, maxY = ys.length ? Math.max(...ys) : 0
  const labelWidth = Math.max(100, Math.min(205, size.width < 600 ? size.width * 0.4 : 205))
  const availableWidth = bounds.right - bounds.left - labelWidth - 24
  view.scale = Math.max(0.12, Math.min(1.2, availableWidth / Math.max(1, maxX - minX), (bounds.bottom - bounds.top) / (maxY - minY + 100)))
  view.x = bounds.left + 12 + (availableWidth - (maxX - minX) * view.scale) / 2 - minX * view.scale
  view.y = (bounds.top + bounds.bottom) / 2 - (minY + maxY) / 2 * view.scale
}
function resize() {
  if (!host.value) return
  const width = host.value.clientWidth, height = host.value.clientHeight
  if (!width || !height) return
  if (width === size.width && height === size.height) return
  const nextVertical = width < 600 && height > width, rotated = nextVertical !== verticalLayout
  size.width = width; size.height = height; verticalLayout = nextVertical
  if (rotated && points.value.length) initialize(false)
  else fit()
}
function position(event) { const rect = surface.value.getBoundingClientRect(); return { x: event.clientX - rect.left, y: event.clientY - rect.top } }
function pointerDown(event) {
  if (event.button !== 0) return
  const pos = position(event), key = event.target.closest('[data-node-key]')?.dataset.nodeKey
  pointer.value = { start: pos, last: pos, node: points.value.find(n => n.key === key), moved: false }; surface.value.setPointerCapture(event.pointerId)
}
function pointerMove(event) {
  const drag = pointer.value
  if (!drag) { if (!event.target.closest('[data-node-key]')) hoveredKey.value = ''; return }
  const pos = position(event)
  if (Math.hypot(pos.x - drag.start.x, pos.y - drag.start.y) > 4) drag.moved = true
  if (!drag.moved) return
  if (drag.node) {
    drag.node.fx = (pos.x - view.x) / view.scale; drag.node.fy = (pos.y - view.y) / view.scale; drag.node.x = drag.node.fx; drag.node.y = drag.node.fy
    simulation.alphaTarget(0.15).restart(); triggerRef(points); triggerRef(links)
  } else { view.x += pos.x - drag.last.x; view.y += pos.y - drag.last.y }
  drag.last = pos
}
function pointerUp(event) { const key = pointer.value?.node?.key, moved = pointer.value?.moved; pointerCancel(event); if (key && !moved) emit('open', key) }
function pointerCancel(event) {
  if (pointer.value?.node) { pointer.value.node.fx = null; pointer.value.node.fy = null; simulation?.alphaTarget(0) }
  pointer.value = null
  if (surface.value?.hasPointerCapture(event.pointerId)) surface.value.releasePointerCapture(event.pointerId)
}
function clearHover() { if (!pointer.value) hoveredKey.value = '' }
function zoomAt(factor, pos = { x: size.width / 2, y: size.height / 2 }) {
  const scale = Math.max(0.12, Math.min(4, view.scale * factor)), ratio = scale / view.scale
  view.x = pos.x - (pos.x - view.x) * ratio; view.y = pos.y - (pos.y - view.y) * ratio; view.scale = scale
}
function onWheel(event) { zoomAt(Math.exp(-event.deltaY * 0.001), position(event)) }
function keyboard(event) {
  const key = event.key
  if (['+', '=', '-', 'Home', 'ArrowLeft', 'ArrowRight', 'ArrowUp', 'ArrowDown', 'Escape'].includes(key)) event.preventDefault()
  if (key === 'Home') fit()
  if (key === '+' || key === '=') zoomAt(1.2)
  if (key === '-') zoomAt(1 / 1.2)
  const step = event.shiftKey ? 100 : 35
  if (key === 'ArrowLeft') view.x += step
  if (key === 'ArrowRight') view.x -= step
  if (key === 'ArrowUp') view.y += step
  if (key === 'ArrowDown') view.y -= step
  if (key === 'Escape') { settingsOpen.value = false; focusedKey.value = ''; hoveredKey.value = '' }
}
function restoreDefaults() { Object.assign(settings, defaults); filter.value = ''; groups.value = []; nextTick(() => initialize(false)) }

// Match the note-label treatment: a single line beside each dot. Test collisions
// in screen space so labels remain legible at every zoom level.
const labels = computed(() => {
  const ordered = [...points.value].sort((a, b) => Number(b.key === emphasisKey.value) - Number(a.key === emphasisKey.value) || b.degree - a.degree || a.key.localeCompare(b.key))
  const occupied = [], result = []
  for (const node of ordered) {
    const important = node.key === emphasisKey.value || node.key === props.focusKey
    if (view.scale < settings.labelFade && !important) continue
    const title = node.kind === 'analysis' ? node.title.split(/[#＃]/)[0].replace(/\s*全片由.*$/, '').trim() : node.title
    let text = '', w = 0
    const maxWidth = Math.max(100, Math.min(205, size.width < 600 ? size.width * 0.4 : 205))
    for (const ch of title) { const advance = ch.charCodeAt(0) > 255 ? 12 : 6.5; if (w + advance > maxWidth) { text += '…'; w += 12; break }; text += ch; w += advance }
    const sx = node.x * view.scale + view.x + nodeRadius(node) * view.scale + 6
    const sy = node.y * view.scale + view.y
    const rect = { x: sx, y: sy - 8, w, h: 16 }
    const outside = rect.x + w > size.width - 8 || sy < 8 || sy > size.height - 8
    const overlaps = occupied.some(b => rect.x < b.x + b.w + 5 && rect.x + rect.w + 5 > b.x && rect.y < b.y + b.h + 3 && rect.y + rect.h + 3 > b.y)
    const coversNode = points.value.some(other => other.key !== node.key && Math.abs(other.y * view.scale + view.y - sy) < 14 && other.x * view.scale + view.x > sx - 10 && other.x * view.scale + view.x < sx + w + 10)
    if ((outside || overlaps || coversNode) && !important) continue
    occupied.push(rect)
    result.push({ key: node.key, x: (sx - view.x) / view.scale, y: (sy + 4 - view.y) / view.scale, text })
  }
  return result
})
watch(graph, value => { emit('stats', { nodes: value.nodes.length, edges: value.edges.length }); initialize() }, { immediate: true })
watch(() => [settings.repulsion, settings.distance, settings.center, settings.linkStrength], () => initialize())
watch(settingsOpen, () => nextTick(fit))
onMounted(() => { observer = new ResizeObserver(resize); observer.observe(host.value); resize(); initialize(false) })
onBeforeUnmount(() => { observer?.disconnect(); simulation?.stop() })
</script>

<style scoped>
.knowledge-graph { position: relative; flex: 1; min-height: 0; width: 100%; overflow: hidden; background: #fff; color: #222; }
.graph-surface { display: block; width: 100%; height: 100%; touch-action: none; outline-offset: -3px; cursor: grab; }
.graph-surface:active { cursor: grabbing; }
.graph-links line { stroke: #dadada; }
.graph-links line.is-highlighted { stroke: #a38ad8; }
.graph-links line.is-dimmed { opacity: .13; }
.graph-node { cursor: pointer; outline: none; }
.graph-node-hit { fill: transparent; }
.graph-node:focus-visible .graph-node-dot { stroke: #b6a1f7; stroke-width: 3; }
.graph-node.is-dimmed { opacity: .18; }
.graph-labels { pointer-events: none; fill: #707070; }
.graph-labels text { paint-order: stroke; stroke: #fff; stroke-width: 3px; stroke-linejoin: round; }
.graph-labels text.is-emphasized { fill: #222; }
.graph-labels text.is-dimmed { opacity: .13; }
.graph-actions { position: absolute; top: 10px; right: 12px; display: flex; align-items: center; gap: 4px; }
.graph-actions button, .graph-group-row button, .graph-search button { display: grid; place-items: center; width: 28px; height: 28px; padding: 0; border: 0; border-radius: 4px; background: transparent; color: #707070; }
.graph-actions button:hover, .graph-actions button.active { color: #222; background: #efefef; }
.graph-actions .lucide { width: 17px; height: 17px; }
.graph-settings { position: absolute; top: 46px; right: 12px; width: 240px; max-height: calc(100% - 60px); display: flex; flex-direction: column; border: 1px solid #e4e4e4; border-radius: 5px; background: #fafafaf7; box-shadow: 0 2px 5px #00000008; }
.graph-settings-scroll { min-height: 0; overflow-y: auto; padding: 4px 0; }
.graph-settings details + details { border-top: 1px solid #e4e4e4; }
.graph-settings summary { display: flex; align-items: center; gap: 6px; list-style: none; padding: 13px 12px; color: #5c5c5c; font-size: 13px; font-weight: 500; cursor: pointer; }
.graph-settings summary::-webkit-details-marker { display: none; }
.graph-settings summary .lucide { width: 12px; height: 12px; color: #ababab; }
.graph-settings details[open] > summary .lucide { transform: rotate(90deg); }
.graph-setting-content { padding: 0 14px 11px; }
.graph-search { display: flex; align-items: center; gap: 6px; height: 30px; padding: 0 7px; margin-bottom: 7px; border: 1px solid #dadada; border-radius: 5px; background: #fff; color: #ababab; }
.graph-search:focus-within { border-color: #a38aef; }
.graph-search > .lucide { width: 13px; height: 13px; }
.graph-search input { min-width: 0; width: 0; flex: 1; border: 0; outline: none; padding: 0; background: transparent; color: #222; font-size: 13px; }
.graph-search button { width: 20px; height: 20px; }
.graph-search button .lucide { width: 12px; height: 12px; }
.graph-switch-row { display: flex; align-items: center; justify-content: space-between; gap: 12px; min-height: 34px; color: #5c5c5c; font-size: 13px; cursor: pointer; }
.graph-switch-row input { position: relative; flex-shrink: 0; appearance: none; border: 0; border-radius: 12px; width: 28px; height: 16px; background: #dadada; margin: 0; cursor: pointer; }
.graph-switch-row input::after { position: absolute; content: ''; width: 12px; height: 12px; top: 2px; left: 2px; border-radius: 50%; background: #fff; box-shadow: 0 1px 2px #00000016; }
.graph-switch-row input:checked { background: #7852ee; }
.graph-switch-row input:checked::after { left: 14px; }
.graph-switch-row input:disabled { opacity: .4; cursor: default; }
.graph-range-row { display: flex; align-items: center; justify-content: space-between; gap: 12px; min-height: 41px; font-size: 13px; color: #5c5c5c; }
.graph-range-row input { width: 88px; min-width: 0; height: 3px; accent-color: #7852ee; cursor: pointer; }
.graph-group-row { display: flex; align-items: center; gap: 6px; margin: 0 0 8px; }
.graph-group-row input[type="color"] { width: 18px; height: 18px; padding: 0; border: 0; border-radius: 50%; overflow: hidden; background: transparent; cursor: pointer; }
.graph-group-row input[type="color"]::-webkit-color-swatch-wrapper { padding: 0; }
.graph-group-row input[type="color"]::-webkit-color-swatch { border: 0; border-radius: 50%; }
.graph-group-row input:not([type="color"]) { min-width: 0; width: 0; flex: 1; border: 1px solid #dadada; border-radius: 4px; padding: 5px 6px; background: #fff; font-size: 12px; color: #222; }
.graph-group-row button { width: 18px; height: 24px; }
.graph-group-row button .lucide { width: 12px; height: 12px; }
.graph-add-group { display: flex; align-items: center; justify-content: center; gap: 5px; width: 100%; height: 29px; border: 1px solid #dadada; border-radius: 5px; background: #fff; color: #707070; font-size: 12px; box-shadow: 0 1px 1px #00000008; }
.graph-add-group .lucide { width: 13px; height: 13px; }
.graph-add-group:hover { background: #f6f6f6; }
.graph-tooltip { position: absolute; max-width: 250px; padding: 7px 11px; border-radius: 5px; background: #333; color: #fafafa; font-size: 12px; line-height: 1.5; pointer-events: none; z-index: 3; box-shadow: 0 2px 8px #00000015; }
.graph-limit { position: absolute; left: 16px; bottom: 16px; font-size: 12px; color: #ababab; }
.graph-empty { position: absolute; inset: 60px 20px; display: flex; flex-direction: column; align-items: center; justify-content: center; color: #ababab; pointer-events: none; text-align: center; }
.graph-empty > .lucide { width: 32px; height: 32px; }
.graph-empty p { font-size: 15px; }
.graph-empty span { font-size: 12px; line-height: 1.6; }
@media (max-width: 660px) { .graph-settings { width: min(240px, calc(100% - 24px)); z-index: 4; } .graph-settings summary { padding-top: 12px; padding-bottom: 12px; } }
</style>
