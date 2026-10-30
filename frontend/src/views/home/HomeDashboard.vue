<template>
  <div class="home-dashboard" :aria-busy="loading">
    <header class="dashboard-heading">
      <div><div class="dashboard-eyebrow"><span /> 工作台 · 数据概览</div><h1>首页</h1><p>从内容采集到知识沉淀，一览工作进展。</p></div>
      <div class="dashboard-heading-actions"><span class="dashboard-date">{{ todayLabel }}</span><button class="dashboard-refresh" :disabled="loading" @click="refresh"><el-icon :class="{ 'dashboard-spinning': loading }"><RefreshRight /></el-icon>{{ loading ? '更新中' : '刷新数据' }}</button></div>
    </header>

    <div v-if="error" class="dashboard-notice" role="alert"><el-icon><Warning /></el-icon><span>{{ overview ? '刷新失败，当前显示上次成功更新的数据。' : '暂时无法加载首页数据，请稍后重试。' }}</span><button :disabled="loading" @click="refresh">重新加载</button></div>
    <div v-if="loading && !overview" class="dashboard-loading"><el-skeleton :rows="12" animated /></div>
    <template v-else-if="overview">
      <section class="dashboard-metrics" aria-label="核心数据">
        <button v-for="metric in metrics" :key="metric.label" class="dashboard-metric" :class="metric.tone" @click="router.push(metric.path)">
          <div class="metric-top"><span>{{ metric.label }}</span><span class="metric-icon"><el-icon><component :is="metric.icon" /></el-icon></span></div>
          <strong>{{ number(metric.value) }}<small>{{ metric.unit }}</small></strong><div class="metric-caption">{{ metric.hint }}<el-icon><ArrowRight /></el-icon></div>
        </button>
      </section>

      <section class="dashboard-shortcuts" aria-label="快捷入口">
        <button v-for="entry in shortcuts" :key="entry.path" @click="router.push(entry.path)"><span class="shortcut-icon" :class="entry.tone"><el-icon><component :is="entry.icon" /></el-icon></span><span><strong>{{ entry.label }}</strong><small>{{ entry.description }}</small></span><el-icon class="shortcut-arrow"><ArrowRight /></el-icon></button>
      </section>

      <div class="dashboard-primary-grid">
        <section class="dashboard-card production-card" aria-labelledby="production-title">
          <div class="dashboard-card-heading"><div><h2 id="production-title"><el-icon><DataLine /></el-icon>知识产出趋势</h2><p title="按当前保留记录的创建日期统计，删除的记录不计入。">每日新增的分析报告、Skill 与创作记录</p></div><div class="dashboard-range" aria-label="趋势时间范围"><button v-for="days in [7, 30]" :key="days" :aria-pressed="range === days" :class="{ selected: range === days }" @click="range = days; hoveredDay = null">近 {{ days }} 天</button></div></div>
          <div class="production-legend"><span v-for="series in trendChart.series" :key="series.key"><i :style="{ background: series.color }" />{{ series.label }}<strong>{{ number(series.total) }}</strong></span></div>
          <div ref="plotElement" class="production-plot">
            <svg class="production-svg" :viewBox="`0 0 ${trendChart.width} ${trendChart.height}`" role="group" :aria-label="`近 ${range} 天知识产出趋势，可聚焦日期查看统计`" @mouseleave="hoveredDay = null">
              <g class="chart-grid" aria-hidden="true"><g v-for="tick in trendChart.yTicks" :key="tick.value"><line :x1="trendChart.padding.left" :x2="trendChart.width - trendChart.padding.right" :y1="tick.y" :y2="tick.y" /><text :x="trendChart.padding.left - 12" :y="tick.y + 4" text-anchor="end">{{ tick.value }}</text></g></g>
              <path v-for="series in trendChart.series" :key="`${series.key}-area`" :d="series.area" :fill="series.color" fill-opacity="0.045" aria-hidden="true" />
              <path v-for="series in trendChart.series" :key="series.key" :d="series.path" fill="none" :stroke="series.color" stroke-width="2.4" stroke-linejoin="round" stroke-linecap="round" aria-hidden="true" />
              <g v-if="selectedDay" aria-hidden="true"><line :x1="selectedDay.x" :x2="selectedDay.x" :y1="trendChart.padding.top" :y2="trendChart.bottom" stroke="#b7c3d5" stroke-dasharray="3 4" /><circle v-for="series in trendChart.series" :key="series.key" :cx="series.points[hoveredDay]?.x" :cy="series.points[hoveredDay]?.y" r="4" :fill="series.color" stroke="#fff" stroke-width="2" /></g>
              <g class="chart-x-labels" aria-hidden="true"><text v-for="tick in trendChart.xTicks" :key="tick.index" :x="tick.x" :y="trendChart.height - 8" :text-anchor="tick.index === 0 ? 'start' : tick.index === trendDays.length - 1 ? 'end' : 'middle'">{{ tick.label }}</text></g>
              <rect v-for="day in trendChart.slots" :key="day.date" :x="Math.max(trendChart.padding.left, day.x - slotWidth / 2)" :y="trendChart.padding.top" :width="day.index === 0 || day.index === trendDays.length - 1 ? slotWidth / 2 : slotWidth" :height="trendChart.bottom - trendChart.padding.top" fill="transparent" tabindex="0" role="button" :aria-label="`${day.date}，报告 ${day.reports}，Skill ${day.skills}，创作 ${day.creations}`" @mouseenter="hoveredDay = day.index" @focus="hoveredDay = day.index" @blur="hoveredDay = null" @click="hoveredDay = day.index" @keydown.enter="hoveredDay = day.index" />
            </svg>
            <div v-if="selectedDay" class="production-tooltip" :class="{ 'align-right': selectedDay.x > trendChart.width * .65 }" :style="{ left: `${selectedDay.x / trendChart.width * 100}%` }"><strong>{{ selectedDay.date }}</strong><span v-for="series in trendChart.series" :key="series.key"><i :style="{ background: series.color }" />{{ series.label }}<b>{{ selectedDay[series.key] }}</b></span></div>
          </div>
          <details class="production-data"><summary>查看每日数据</summary><div><table><thead><tr><th>日期</th><th>分析报告</th><th>新增 Skill</th><th>创作记录</th></tr></thead><tbody><tr v-for="day in trendDays" :key="day.date"><td>{{ day.date }}</td><td>{{ day.reports }}</td><td>{{ day.skills }}</td><td>{{ day.creations }}</td></tr></tbody></table></div></details>
        </section>

        <section class="dashboard-card tasks-overview" aria-labelledby="tasks-title">
          <div class="dashboard-card-heading"><div><h2 id="tasks-title"><el-icon><PieChart /></el-icon>任务概览</h2><p>已保存任务的执行状态</p></div><button class="dashboard-text-link" @click="router.push('/tasks')">全部任务<el-icon><ArrowRight /></el-icon></button></div>
          <div class="task-chart-body"><svg viewBox="0 0 160 160" class="task-donut" role="img" :aria-label="`累计 ${taskDonut.total} 个任务，${taskBreakdown.map(row => `${row.label} ${row.count}`).join('，')}`"><circle cx="80" cy="80" r="58" fill="none" stroke="#edf1f6" stroke-width="14" /><g transform="rotate(-90 80 80)"><circle v-for="segment in taskDonut.segments" :key="segment.key" cx="80" cy="80" r="58" fill="none" :stroke="segment.color" stroke-width="14" :stroke-dasharray="`${segment.length} ${segment.circumference - segment.length}`" :stroke-dashoffset="segment.offset" /></g><text x="80" y="78" class="donut-number">{{ number(taskDonut.total) }}</text><text x="80" y="101" class="donut-label">累计任务</text></svg><div class="task-chart-legend"><div v-for="row in taskBreakdown" :key="row.key" :class="{ 'zero-value': !row.count }"><i :style="{ background: row.color }" /><span>{{ row.label }}</span><strong>{{ number(row.count) }}</strong></div></div></div>
          <div class="analysis-coverage"><div><span>作品分析覆盖</span><strong>{{ coverageLabel }}<small>{{ summary.reports }} / {{ summary.videos }}</small></strong></div><div class="coverage-track" role="progressbar" aria-label="已有报告的作品占比" :aria-valuenow="coverage" aria-valuemin="0" aria-valuemax="100"><span :style="{ width: `${coverage}%` }" /></div><p><span>{{ number(analysisCounts.none || 0) }} 份作品待分析<template v-if="analysisCounts.failed"> · {{ number(analysisCounts.failed) }} 份分析失败</template></span><button @click="router.push('/videos')">前往视频库<el-icon><ArrowRight /></el-icon></button></p></div>
        </section>
      </div>

      <div class="dashboard-secondary-grid">
        <section class="dashboard-card recent-knowledge" aria-labelledby="knowledge-title">
          <div class="dashboard-card-heading"><div><h2 id="knowledge-title"><el-icon><FolderOpened /></el-icon>最近更新的知识</h2><p>让可复用的方法持续积累</p></div><button class="dashboard-text-link" @click="router.push('/knowledge')">知识库<el-icon><ArrowRight /></el-icon></button></div>
          <div v-if="overview.recentSkills.length" class="recent-knowledge-list"><button v-for="skill in overview.recentSkills" :key="skill.id" :title="skill.name" @click="router.push(`/knowledge/skill-${skill.id}`)"><span class="recent-note-icon"><el-icon><Document /></el-icon></span><span class="recent-note-content"><strong>{{ skill.name }}</strong><small>{{ skillScope[skill.scope]?.label || 'Skill' }}<i />{{ skill.creatorNickname || skill.trackName || '自由融合' }}</small></span><time>{{ shortDate(skill.updateTime) }}</time><el-icon class="recent-note-arrow"><ArrowRight /></el-icon></button></div>
          <div v-else class="dashboard-empty"><el-icon><DocumentAdd /></el-icon><p>还没有 Skill 文档</p><span>分析视频并提炼 Skill 后，会自动出现在这里。</span><button @click="router.push('/creators')">前往博主中心</button></div>
        </section>

        <section class="dashboard-card tracks-overview" aria-labelledby="tracks-title">
          <div class="dashboard-card-heading"><div><h2 id="tracks-title"><el-icon><Histogram /></el-icon>赛道与知识分布</h2><p>{{ summary.tracks }} 个赛道 · 按作品数量排序</p></div><button class="dashboard-icon-link" aria-label="管理赛道" title="管理赛道" @click="router.push('/tracks')"><el-icon><ArrowRight /></el-icon></button></div>
          <div v-if="overview.tracks.length" class="track-distribution"><div v-for="track in overview.tracks" :key="track.id" class="track-distribution-row"><div><span :title="track.name">{{ track.name }}</span><strong>{{ number(track.videos) }}<small>份作品</small></strong></div><div class="track-bar"><span :style="{ width: `${track.videos / maxTrackVideos * 100}%` }" /></div><p>{{ track.creators }} 位博主<span>{{ track.skills }} 份 Skill</span></p></div><small v-if="summary.tracks > 6" class="track-limit-note">展示作品最多的 6 个赛道</small></div>
          <div v-else class="dashboard-empty compact"><el-icon><CollectionTag /></el-icon><p>还没有赛道</p><button @click="router.push('/tracks')">创建赛道</button></div>
          <div class="skill-distribution"><h3>Skill 类型<span>{{ number(summary.skills) }} 份</span></h3><div class="skill-scope-bar" role="img" :aria-label="skillBreakdown.map(row => `${row.label} ${row.count}`).join('，')"><span v-for="row in skillBreakdown" :key="row.key" :style="{ width: `${summary.skills ? row.count / summary.skills * 100 : 0}%`, background: row.color }" :title="`${row.label} ${row.count}`" /></div><div class="skill-scope-legend"><span v-for="row in skillBreakdown" :key="row.key"><i :style="{ background: row.color }" />{{ row.label }}<strong>{{ row.count }}</strong></span></div></div>
        </section>

        <section class="dashboard-card recent-tasks" aria-labelledby="recent-tasks-title">
          <div class="dashboard-card-heading"><div><h2 id="recent-tasks-title"><el-icon><Clock /></el-icon>最近任务</h2><p>{{ activeTasks ? `${activeTasks} 个任务正在运行或排队` : '当前没有运行或排队的任务' }}</p></div><button class="dashboard-icon-link" aria-label="查看任务管理" title="查看任务管理" @click="router.push('/tasks')"><el-icon><ArrowRight /></el-icon></button></div>
          <div v-if="overview.recentTasks.length" class="recent-task-list"><div v-for="task in overview.recentTasks" :key="task.id" class="recent-task-row"><span class="recent-task-symbol" :class="task.status"><el-icon><CircleCheck v-if="task.status === 'success'" /><Warning v-else-if="task.status === 'failed'" /><Loading v-else-if="task.status === 'running'" /><Clock v-else /></el-icon></span><div><strong :title="task.title">{{ task.title }}</strong><small>{{ taskType[task.type]?.label || task.type }}<i />{{ shortDate(task.createTime) }}</small></div><span class="recent-task-status" :class="task.status">{{ taskStatus[task.status]?.label || task.status }}{{ task.status === 'running' ? ` ${task.progress}%` : '' }}</span></div></div>
          <div v-else class="dashboard-empty"><el-icon><List /></el-icon><p>还没有执行记录</p><span>拉取、分析和蒸馏任务的进展会显示在这里。</span></div>
        </section>
      </div>

      <footer class="dashboard-system"><div><el-icon><Cpu /></el-icon><span>当前启用模型</span><button :title="summary.activeModel || '尚未配置模型'" @click="router.push('/models')">{{ summary.activeModel || '尚未配置模型' }}<el-icon><ArrowRight /></el-icon></button></div><div><el-icon><User /></el-icon><button @click="router.push('/accounts')">{{ summary.availableAccounts }} 个有效账号</button></div><span class="dashboard-updated"><i :class="{ stale: error }" />{{ error ? '等待重新同步' : `更新于 ${overview.updatedAt.slice(11, 16)} · 每 30 秒自动更新` }}</span></footer>
    </template>
  </div>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { dashboardApi } from '@/api'
import { skillScope, taskStatus, taskType } from '@/utils/dict'
import { buildTrendChart, donutSegments } from '@/utils/dashboardCharts'

const router = useRouter(), overview = ref(null), loading = ref(false), error = ref(false), range = ref(7), hoveredDay = ref(null)
const plotElement = ref(), plotWidth = ref(640)
let timer, plotObserver, disposed = false
const number = value => new Intl.NumberFormat('zh-CN').format(value || 0)
const todayLabel = computed(() => new Intl.DateTimeFormat('zh-CN', { month: 'long', day: 'numeric', weekday: 'long' }).format(overview.value?.updatedAt ? new Date(overview.value.updatedAt.replace(' ', 'T')) : new Date()))
const summary = computed(() => overview.value?.summary || {})
const taskCounts = computed(() => Object.fromEntries((overview.value?.taskStatuses || []).map(row => [row.key, row.count])))
const analysisCounts = computed(() => Object.fromEntries((overview.value?.analysisStatuses || []).map(row => [row.key, row.count])))
const activeTasks = computed(() => (taskCounts.value.running || 0) + (taskCounts.value.pending || 0))
const coverage = computed(() => summary.value.videos ? Math.min(100, summary.value.reports / summary.value.videos * 100) : 0)
const coverageLabel = computed(() => `${coverage.value.toFixed(1).replace(/\.0$/, '')}%`)
const metrics = computed(() => [
  { label: '博主总数', icon: 'UserFilled', value: summary.value.creators, unit: '位', hint: `今日新增 ${summary.value.todayCreators} 位 · ${summary.value.tracks} 个赛道`, path: '/creators', tone: 'blue' },
  { label: '作品总数', icon: 'VideoCamera', value: summary.value.videos, unit: '份', hint: `今日收录 ${summary.value.todayVideos} 份作品`, path: '/videos', tone: 'cyan' },
  { label: '分析报告', icon: 'Document', value: summary.value.reports, unit: '份', hint: `已覆盖 ${coverageLabel.value} 的作品`, path: '/videos', tone: 'teal' },
  { label: 'Skill 总数', icon: 'Collection', value: summary.value.skills, unit: '份', hint: `今日新增 ${summary.value.todaySkills} 份 Skill`, path: '/knowledge', tone: 'amber' },
  { label: '创作记录', icon: 'EditPen', value: summary.value.creations, unit: '份', hint: `今日新增 ${summary.value.todayCreations} 份创作`, path: '/creations', tone: 'rose' },
  { label: '进行中任务', icon: 'Timer', value: activeTasks.value, unit: '个', hint: `运行 ${taskCounts.value.running || 0} · 排队 ${taskCounts.value.pending || 0}`, path: '/tasks', tone: 'slate' }
])
const shortcuts = [
  { label: '博主中心', description: '管理博主与内容来源', icon: 'User', path: '/creators', tone: 'blue' },
  { label: '视频分析', description: '查看作品与分析报告', icon: 'VideoCamera', path: '/videos', tone: 'teal' },
  { label: '知识库', description: '阅读 Skill 与知识图谱', icon: 'Connection', path: '/knowledge', tone: 'amber' },
  { label: '任务中心', description: '查看进度与执行记录', icon: 'Monitor', path: '/tasks', tone: 'slate' }
]
const trendDays = computed(() => (overview.value?.trend || []).slice(-range.value))
const trendChart = computed(() => buildTrendChart(trendDays.value, plotWidth.value, plotWidth.value < 400 ? 190 : 220))
const slotWidth = computed(() => (trendChart.value.width - trendChart.value.padding.left - trendChart.value.padding.right) / Math.max(1, trendDays.value.length - 1))
const selectedDay = computed(() => hoveredDay.value === null ? null : trendChart.value.slots[hoveredDay.value])
const taskColors = { running: '#5b8def', pending: '#e9b45b', success: '#54b59d', failed: '#e77f7f', canceled: '#b6c0cc' }
const taskBreakdown = computed(() => (overview.value?.taskStatuses || []).map(row => ({ ...row, label: taskStatus[row.key]?.label || '其他', color: taskColors[row.key] || '#aab4c0' })))
const taskDonut = computed(() => donutSegments(taskBreakdown.value))
const scopeColors = { focused: '#8faedc', creator: '#5b8def', track: '#54b59d', fusion: '#e9b45b' }
const skillBreakdown = computed(() => (overview.value?.skillScopes || []).map(row => ({ ...row, label: (skillScope[row.key]?.label || '其他 Skill').replace(' Skill', ''), color: scopeColors[row.key] || '#b6c0cc' })))
const maxTrackVideos = computed(() => Math.max(1, ...(overview.value?.tracks || []).map(track => track.videos)))
const shortDate = value => value ? value.replace('T', ' ').slice(5, 16) : '—'

async function refresh() {
  if (loading.value || disposed) return
  loading.value = true
  try { const data = await dashboardApi.overview(); if (!disposed) { overview.value = data; error.value = false } }
  catch { if (!disposed) error.value = true }
  finally { if (!disposed) loading.value = false }
}
function resumeRefresh() { if (document.visibilityState === 'visible') refresh() }
watch(plotElement, element => {
  plotObserver?.disconnect()
  if (!element) return
  const resize = () => { plotWidth.value = Math.max(240, Math.round(element.clientWidth)) }
  resize(); plotObserver = new ResizeObserver(resize); plotObserver.observe(element)
})
onMounted(() => { refresh(); timer = setInterval(resumeRefresh, 30000); document.addEventListener('visibilitychange', resumeRefresh) })
onBeforeUnmount(() => { disposed = true; plotObserver?.disconnect(); clearInterval(timer); document.removeEventListener('visibilitychange', resumeRefresh) })
</script>

<style scoped src="./home.css" />
