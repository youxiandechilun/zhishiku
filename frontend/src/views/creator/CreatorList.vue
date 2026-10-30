<template>
  <div class="page">
    <div class="panel filter">
      <el-form :model="query" inline @submit.prevent>
        <el-form-item label="关键词">
          <el-input v-model="query.keyword" placeholder="昵称 / 抖音号" clearable style="width: 180px" @keyup.enter="search" />
        </el-form-item>
        <el-form-item label="赛道">
          <el-select v-model="query.trackId" placeholder="全部赛道" clearable style="width: 160px">
            <el-option v-for="t in tracks" :key="t.id" :label="t.name" :value="t.id" />
            <el-option label="未分类" :value="-1" />
          </el-select>
        </el-form-item>
        <el-form-item label="拉取状态">
          <el-select v-model="query.fetchStatus" placeholder="全部" clearable style="width: 120px">
            <el-option v-for="o in options(fetchStatus)" :key="o.value" :label="o.label" :value="o.value" />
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
            style="width: 260px"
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
        <el-button type="primary" icon="Plus" @click="formDialog.open(null, query.trackId > 0 ? query.trackId : undefined)">
          添加博主
        </el-button>
        <el-button type="danger" icon="Delete" plain :disabled="!selection.length" @click="removeSelected">删除</el-button>
        <el-button icon="RefreshRight" plain :disabled="!selection.length" @click="refreshSelected">重新拉取</el-button>
        <el-checkbox
          v-if="view === 'card'"
          :model-value="allChecked"
          :indeterminate="selection.length > 0 && !allChecked"
          :disabled="!rows.length"
          style="margin-left: 8px"
          @change="toggleAll"
        >
          全选本页
        </el-checkbox>
        <div class="spacer" />
        <el-radio-group v-model="view" size="small">
          <el-radio-button value="card"><el-icon><Grid /></el-icon> 卡片</el-radio-button>
          <el-radio-button value="table"><el-icon><Tickets /></el-icon> 表格</el-radio-button>
        </el-radio-group>
      </div>

      <!-- 卡片视图 -->
      <div v-if="view === 'card'" v-loading="loading" class="cards">
        <el-empty v-if="!rows.length" description="还没有博主，点击「添加博主」粘贴主页链接即可" />
        <div
          v-for="c in rows"
          :key="c.id"
          class="card"
          :class="{ checked: checkedIds.has(c.id) }"
          @click="router.push(`/creators/${c.id}`)"
        >
          <el-checkbox class="card-check" :model-value="checkedIds.has(c.id)" @click.stop @change="toggle(c)" />
          <div class="card-head">
            <el-avatar :size="56" :src="mediaUrl(c.avatar)">{{ c.nickname?.slice(0, 1) }}</el-avatar>
            <div class="card-title">
              <div class="name">{{ c.nickname }}</div>
              <div class="muted">抖音号：{{ c.uniqueId || '-' }}</div>
              <div class="tags">
                <el-tag v-if="c.trackName" :color="c.trackColor" effect="dark" size="small" style="border: none">
                  {{ c.trackName }}
                </el-tag>
                <el-tag v-else type="info" size="small">未分类</el-tag>
                <DictTag v-if="c.fetchStatus !== 'done'" :dict="fetchStatus" :value="c.fetchStatus" />
              </div>
            </div>
          </div>
          <div class="signature ellipsis-2">{{ c.signature || c.remark || '暂无简介' }}</div>
          <div class="stats">
            <div><b>{{ formatCount(c.followerCount) }}</b><span>粉丝</span></div>
            <div><b>{{ c.videoCount }}</b><span>已拉取</span></div>
            <div><b>{{ c.analyzedCount }}</b><span>已分析</span></div>
            <div><b>{{ c.skillCount }}</b><span>技能</span></div>
          </div>
          <div class="card-actions" @click.stop>
            <el-button link type="success" icon="MagicStick" @click="composeDialog.open({ creatorId: c.id })">蒸馏 Skill</el-button>
            <el-button link type="primary" icon="Edit" @click="formDialog.open(c)">编辑</el-button>
            <el-button link type="danger" icon="Delete" @click="removeOne(c)">删除</el-button>
          </div>
        </div>
      </div>

      <!-- 表格视图 -->
      <el-table
        v-else
        ref="tableRef"
        v-loading="loading"
        :data="rows"
        border
        row-key="id"
        @selection-change="onSelectionChange"
        @row-click="(row) => router.push(`/creators/${row.id}`)"
      >
        <el-table-column type="selection" width="48" align="center" />
        <el-table-column label="博主" min-width="200">
          <template #default="{ row }">
            <div style="display: flex; align-items: center; gap: 10px">
              <el-avatar :size="36" :src="mediaUrl(row.avatar)">{{ row.nickname?.slice(0, 1) }}</el-avatar>
              <div>
                <div>{{ row.nickname }}</div>
                <div class="muted">{{ row.uniqueId }}</div>
              </div>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="赛道" width="120" align="center">
          <template #default="{ row }">
            <el-tag v-if="row.trackName" :color="row.trackColor" effect="dark" size="small" style="border: none">
              {{ row.trackName }}
            </el-tag>
            <el-tag v-else type="info" size="small">未分类</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="粉丝" width="100" align="center">
          <template #default="{ row }">{{ formatCount(row.followerCount) }}</template>
        </el-table-column>
        <el-table-column prop="videoCount" label="已拉取" width="80" align="center" />
        <el-table-column prop="analyzedCount" label="已分析" width="80" align="center" />
        <el-table-column prop="skillCount" label="技能" width="70" align="center" />
        <el-table-column label="拉取状态" width="100" align="center">
          <template #default="{ row }"><DictTag :dict="fetchStatus" :value="row.fetchStatus" /></template>
        </el-table-column>
        <el-table-column prop="createTime" label="添加时间" width="170" align="center" />
        <el-table-column label="操作" width="265" align="center" fixed="right">
          <template #default="{ row }">
            <div @click.stop>
              <el-button link type="primary" icon="View" @click="router.push(`/creators/${row.id}`)">详情</el-button>
              <el-button link type="success" icon="MagicStick" @click="composeDialog.open({ creatorId: row.id })">蒸馏</el-button>
              <el-button link type="primary" icon="Edit" @click="formDialog.open(row)">编辑</el-button>
              <el-button link type="danger" icon="Delete" @click="removeOne(row)">删除</el-button>
            </div>
          </template>
        </el-table-column>
      </el-table>

      <Pagination
        v-model:page-num="query.pageNum"
        v-model:page-size="query.pageSize"
        :total="total"
        :page-sizes="[12, 24, 48, 96]"
        @change="load"
      />
    </div>

    <CreatorFormDialog ref="formDialog" @saved="load" />
    <SkillComposeDialog ref="composeDialog" />

    <el-dialog v-model="refreshDialog.visible" title="重新拉取作品" width="420px" align-center append-to-body>
      <el-form label-width="96px">
        <el-form-item label="博主">已选 {{ selection.length }} 位</el-form-item>
        <el-form-item label="最新作品">
          <el-input-number v-model="refreshDialog.count" :min="1" :max="1000" :step="10" />
        </el-form-item>
        <el-form-item label="最热作品">
          <el-input-number v-model="refreshDialog.popularCount" :min="0" :max="1000" :step="10" />
        </el-form-item>
        <div class="form-tip" style="padding-left: 96px">已存在的作品会更新点赞等数据，不会重复添加</div>
      </el-form>
      <template #footer>
        <el-button @click="refreshDialog.visible = false">取消</el-button>
        <el-button type="primary" @click="doRefresh">开始拉取</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, onUnmounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { creatorApi, settingApi } from '@/api'
import { mediaUrl } from '@/utils/request'
import { fetchStatus, formatCount, options } from '@/utils/dict'
import { useTable } from '@/utils/useTable'
import { useTrackOptions } from '@/utils/options'
import Pagination from '@/components/Pagination.vue'
import DictTag from '@/components/DictTag.vue'
import CreatorFormDialog from './CreatorFormDialog.vue'
import SkillComposeDialog from '@/components/SkillComposeDialog.vue'

const route = useRoute()
const router = useRouter()
const { tracks, loadTracks } = useTrackOptions()
const routeTrack = route.query.trackId ? Number(route.query.trackId) : undefined
const { query, dateRange, rows, total, loading, selection, load, search, reset, onSelectionChange, confirmRemove } =
  useTable(creatorApi.page, { pageSize: 12, keyword: '', trackId: routeTrack, fetchStatus: '' })

const view = ref(localStorage.getItem('creatorView') || 'card')
const formDialog = ref()
const composeDialog = ref()
const refreshDialog = reactive({ visible: false, count: 30, popularCount: 30 })

watch(view, (v) => {
  localStorage.setItem('creatorView', v)
  selection.value = []
})

// 卡片视图的多选
const checkedIds = computed(() => new Set(selection.value.map((r) => r.id)))
const allChecked = computed(() => rows.value.length > 0 && rows.value.every((r) => checkedIds.value.has(r.id)))
function toggle(c) {
  selection.value = checkedIds.value.has(c.id) ? selection.value.filter((r) => r.id !== c.id) : [...selection.value, c]
}
function toggleAll(v) {
  selection.value = v ? [...rows.value] : []
}
watch(rows, () => {
  if (view.value === 'card') {
    const ids = new Set(rows.value.map((r) => r.id))
    selection.value = selection.value.filter((r) => ids.has(r.id))
  }
})

function removeSelected() {
  confirmRemove(creatorApi.remove, null, `选中的 ${selection.value.length} 位博主（含其视频、分析报告和技能）`)
}
function removeOne(c) {
  confirmRemove(creatorApi.remove, [c.id], `博主「${c.nickname}」（含其视频、分析报告和技能）`)
}

async function refreshSelected() {
  const settings = await settingApi.get()
  refreshDialog.count = settings.defaultFetchCount
  refreshDialog.popularCount = settings.defaultPopularCount ?? 30
  refreshDialog.visible = true
}
async function doRefresh() {
  await creatorApi.refresh(selection.value.map((r) => r.id), refreshDialog.count, refreshDialog.popularCount)
  refreshDialog.visible = false
  ElMessage.success('已加入任务队列，可在「任务管理」查看进度')
  load()
}

// 有博主正在拉取时自动刷新
let timer
onMounted(() => {
  loadTracks()
  load()
  timer = setInterval(() => {
    if (rows.value.some((r) => ['pending', 'fetching'].includes(r.fetchStatus))) load(true)
  }, 4000)
})
onUnmounted(() => clearInterval(timer))
</script>

<style scoped>
.cards {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(280px, 1fr));
  gap: 14px;
  min-height: 160px;
}
.cards .el-empty {
  grid-column: 1 / -1;
}
.card {
  position: relative;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 10px;
  padding: 16px;
  cursor: pointer;
  transition: all 0.2s;
  background: #fff;
}
.card:hover {
  box-shadow: 0 4px 16px rgba(0, 0, 0, 0.08);
  border-color: var(--el-color-primary-light-5);
}
.card.checked {
  border-color: var(--el-color-primary);
  background: var(--el-color-primary-light-9);
}
.card-check {
  position: absolute;
  top: 6px;
  right: 12px;
}
.card-head {
  display: flex;
  gap: 12px;
  align-items: center;
}
.card-title .name {
  font-size: 16px;
  font-weight: 600;
  margin-bottom: 2px;
}
.card-title .tags {
  display: flex;
  gap: 6px;
  margin-top: 6px;
}
.signature {
  margin: 12px 0;
  font-size: 13px;
  color: var(--el-text-color-regular);
  min-height: 40px;
  line-height: 20px;
}
.stats {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  text-align: center;
  padding: 10px 0;
  background: var(--el-fill-color-lighter);
  border-radius: 6px;
}
.stats b {
  display: block;
  font-size: 16px;
}
.stats span {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.card-actions {
  display: flex;
  justify-content: flex-end;
  margin-top: 8px;
}
</style>
