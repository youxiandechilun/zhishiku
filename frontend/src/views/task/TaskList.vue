<template>
  <div class="page">
    <div class="stat-row">
      <div
        v-for="(v, k) in taskStatus"
        :key="k"
        class="panel stat"
        :class="{ active: query.status === k }"
        @click="filterStatus(k)"
      >
        <div class="muted">{{ v.label }}</div>
        <div class="num" :class="v.type">{{ stats[k] ?? 0 }}</div>
      </div>
    </div>

    <div class="panel filter">
      <el-form :model="query" inline @submit.prevent>
        <el-form-item label="关键词">
          <el-input v-model="query.keyword" placeholder="任务名称" clearable style="width: 180px" @keyup.enter="search" />
        </el-form-item>
        <el-form-item label="任务类型">
          <el-select v-model="query.type" placeholder="全部" clearable style="width: 130px">
            <el-option v-for="o in options(taskType)" :key="o.value" :label="o.label" :value="o.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="query.status" placeholder="全部" clearable style="width: 120px">
            <el-option v-for="o in options(taskStatus)" :key="o.value" :label="o.label" :value="o.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="博主">
          <el-select v-model="query.creatorId" placeholder="全部博主" clearable filterable style="width: 150px">
            <el-option v-for="c in creators" :key="c.id" :label="c.nickname" :value="c.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="创建时间">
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
        <el-button type="primary" icon="RefreshRight" plain :disabled="!selection.length" @click="retry()">重试</el-button>
        <el-button type="warning" icon="VideoPause" plain :disabled="!selection.length" @click="cancel()">取消</el-button>
        <el-button type="danger" icon="Delete" plain :disabled="!selection.length" @click="removeSelected">删除</el-button>
        <div class="spacer" />
        <el-switch v-model="autoRefresh" active-text="自动刷新" />
      </div>

      <el-table v-loading="loading" :data="rows" border @selection-change="onSelectionChange">
        <el-table-column type="selection" width="48" align="center" />
        <el-table-column label="任务" min-width="260">
          <template #default="{ row }">
            <div>{{ row.title }}</div>
            <div v-if="row.error" class="error ellipsis-2">{{ row.error }}</div>
          </template>
        </el-table-column>
        <el-table-column label="类型" width="100" align="center">
          <template #default="{ row }"><DictTag :dict="taskType" :value="row.type" /></template>
        </el-table-column>
        <el-table-column label="博主" width="120" show-overflow-tooltip>
          <template #default="{ row }">
            <el-link v-if="row.creatorId" @click="router.push(`/creators/${row.creatorId}`)">{{ row.creatorNickname }}</el-link>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="90" align="center">
          <template #default="{ row }"><DictTag :dict="taskStatus" :value="row.status" /></template>
        </el-table-column>
        <el-table-column label="进度" width="220">
          <template #default="{ row }">
            <el-progress
              :percentage="row.progress"
              :status="row.status === 'success' ? 'success' : row.status === 'failed' ? 'exception' : undefined"
              :stroke-width="10"
            />
            <div class="muted ellipsis-2">{{ row.stage }}</div>
          </template>
        </el-table-column>
        <el-table-column label="Token（输入/输出）" width="140" align="center">
          <template #default="{ row }">
            {{ row.inputTokens || row.outputTokens ? `${row.inputTokens} / ${row.outputTokens}` : '-' }}
          </template>
        </el-table-column>
        <el-table-column prop="createTime" label="创建时间" width="165" align="center" />
        <el-table-column label="耗时" width="90" align="center">
          <template #default="{ row }">{{ costTime(row.startTime, row.finishTime) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="230" align="center" fixed="right">
          <template #default="{ row }">
            <div
              v-if="row.status === 'success' && ['analyze_video', 'distill_skill', 'distill_auto', 'compose_skill'].includes(row.type)"
              class="result-actions"
            >
              <template v-if="row.type === 'analyze_video' && row.videoId">
                <el-button link type="primary" icon="View" @click="videoDrawer.open(row.videoId)">查看报告</el-button>
                <el-button v-if="row.creatorId" link type="success" icon="Collection" @click="openDistill(row)">提炼入库</el-button>
              </template>
              <el-button v-else-if="['distill_skill', 'distill_auto', 'compose_skill'].includes(row.type)" link type="success" icon="Collection" @click="viewSkill(row)">
                查看 Skill
              </el-button>
            </div>
            <el-button link type="primary" icon="Document" @click="openLog(row)">日志</el-button>
            <el-button v-if="['failed', 'canceled'].includes(row.status)" link type="primary" icon="RefreshRight" @click="retry([row.id])">
              重试
            </el-button>
            <el-button v-if="['pending', 'running'].includes(row.status)" link type="warning" icon="VideoPause" @click="cancel([row.id])">
              取消
            </el-button>
            <el-button
              v-if="!['pending', 'running'].includes(row.status)"
              link
              type="danger"
              icon="Delete"
              @click="confirmRemove(taskApi.remove, [row.id], '这个任务')"
            >
              删除
            </el-button>
          </template>
        </el-table-column>
      </el-table>

      <Pagination v-model:page-num="query.pageNum" v-model:page-size="query.pageSize" :total="total" @change="load" />
    </div>

    <el-dialog v-model="log.visible" :title="log.task?.title" width="760px" align-center append-to-body>
      <div v-if="log.task" class="log-meta">
        <DictTag :dict="taskStatus" :value="log.task.status" />
        <span class="muted">{{ log.task.stage }}</span>
      </div>
      <el-alert v-if="log.task?.error" :title="log.task.error" type="error" :closable="false" style="margin-bottom: 10px" />
      <pre ref="logRef" class="log">{{ log.task?.logs || '暂无日志' }}</pre>
      <template #footer>
        <el-button @click="log.visible = false">关闭</el-button>
      </template>
    </el-dialog>
    <VideoDrawer ref="videoDrawer" @changed="refresh" />
    <DistillDialog ref="distillDialog" @submitted="refresh" />
  </div>
</template>

<script setup>
import { nextTick, onMounted, onUnmounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { taskApi } from '@/api'
import { costTime, options, taskStatus, taskType } from '@/utils/dict'
import { useTable } from '@/utils/useTable'
import { useCreatorOptions } from '@/utils/options'
import Pagination from '@/components/Pagination.vue'
import DictTag from '@/components/DictTag.vue'
import VideoDrawer from '@/components/VideoDrawer.vue'
import DistillDialog from '@/components/DistillDialog.vue'

const router = useRouter()
const { creators, loadCreators } = useCreatorOptions()
const { query, dateRange, rows, total, loading, selection, load, search, reset, onSelectionChange, confirmRemove } =
  useTable(taskApi.page, { keyword: '', type: '', status: '', creatorId: undefined })
const stats = ref({})
const autoRefresh = ref(true)
const logRef = ref()
const log = reactive({ visible: false, task: null })
const videoDrawer = ref()
const distillDialog = ref()
async function viewSkill(row) {
  const detail = await taskApi.detail(row.id)
  let result
  try { result = JSON.parse(detail.result || '{}') } catch { result = {} }
  router.push(result.skillId ? `/skills/${result.skillId}` : '/skills')
}

async function loadStats() {
  stats.value = await taskApi.stats()
}

function filterStatus(k) {
  query.status = query.status === k ? '' : k
  search()
}

async function retry(ids) {
  await taskApi.retry(ids || selection.value.map((r) => r.id))
  ElMessage.success('已重新加入队列')
  refresh()
}

async function cancel(ids) {
  await taskApi.cancel(ids || selection.value.map((r) => r.id))
  ElMessage.success('已取消')
  refresh()
}

function removeSelected() {
  confirmRemove(taskApi.remove, null, `选中的 ${selection.value.length} 个任务（排队中和运行中的不会删除）`).then(loadStats)
}

async function openLog(row) {
  log.task = await taskApi.detail(row.id)
  log.visible = true
  scrollLog()
}

function openDistill(row) {
  distillDialog.value.open({
    creatorId: row.creatorId,
    creatorName: row.creatorNickname,
    videoIds: [row.videoId]
  })
}

function scrollLog() {
  nextTick(() => {
    if (logRef.value) logRef.value.scrollTop = logRef.value.scrollHeight
  })
}

function refresh() {
  load(true)
  loadStats()
}

let timer
onMounted(() => {
  loadCreators()
  load()
  loadStats()
  timer = setInterval(async () => {
    if (!autoRefresh.value) return
    loadStats()
    if (rows.value.some((r) => ['pending', 'running'].includes(r.status)) || (stats.value.running || stats.value.pending)) {
      load(true)
    }
    if (log.visible && ['pending', 'running'].includes(log.task?.status)) {
      log.task = await taskApi.detail(log.task.id)
      scrollLog()
    }
  }, 3000)
})
onUnmounted(() => clearInterval(timer))
</script>

<style scoped>
.stat-row {
  display: grid;
  grid-template-columns: repeat(5, 1fr);
  gap: 12px;
}
.stat {
  cursor: pointer;
  padding-bottom: 14px;
  border: 2px solid transparent;
}
.stat.active {
  border-color: var(--el-color-primary);
}
.stat .num {
  font-size: 26px;
  font-weight: 600;
  margin-top: 4px;
}
.num.warning { color: var(--el-color-warning); }
.num.primary { color: var(--el-color-primary); }
.num.success { color: var(--el-color-success); }
.num.danger { color: var(--el-color-danger); }
.num.info { color: var(--el-color-info); }
.error {
  color: var(--el-color-danger);
  font-size: 12px;
  margin-top: 2px;
}
.result-actions {
  display: flex;
  justify-content: center;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 6px;
}
.result-actions .el-button + .el-button {
  margin-left: 0;
}
.log-meta {
  display: flex;
  gap: 8px;
  align-items: center;
  margin-bottom: 10px;
}
.log {
  background: #1e1e1e;
  color: #d4d4d4;
  padding: 12px;
  border-radius: 6px;
  max-height: 55vh;
  overflow: auto;
  font-size: 12px;
  line-height: 1.7;
  white-space: pre-wrap;
  margin: 0;
}
</style>
