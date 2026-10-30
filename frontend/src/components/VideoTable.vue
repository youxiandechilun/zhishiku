<template>
  <div>
    <el-form :model="query" inline class="filter-form" @submit.prevent>
      <el-form-item label="关键词">
        <el-input v-model="query.keyword" placeholder="标题 / 主题" clearable style="width: 180px" @keyup.enter="search" />
      </el-form-item>
      <el-form-item v-if="!creatorId" label="博主">
        <el-select v-model="query.creatorId" placeholder="全部博主" clearable filterable style="width: 160px">
          <el-option v-for="c in creators" :key="c.id" :label="c.nickname" :value="c.id" />
        </el-select>
      </el-form-item>
      <el-form-item label="分析状态">
        <el-select v-model="query.analysisStatus" placeholder="全部" clearable style="width: 120px">
          <el-option v-for="o in options(analysisStatus)" :key="o.value" :label="o.label" :value="o.value" />
        </el-select>
      </el-form-item>
      <el-form-item label="发布时间">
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
      <el-form-item label="排序">
        <el-select v-model="query.orderBy" style="width: 120px" @change="search">
          <el-option label="最新发布" value="publish" />
          <el-option label="点赞最多" value="digg" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" icon="Search" @click="search">查询</el-button>
        <el-button icon="Refresh" @click="reset">重置</el-button>
      </el-form-item>
    </el-form>

    <div class="toolbar">
      <el-button icon="Link" @click="importDialog.open()">分享链接添加</el-button>
      <el-button type="primary" icon="MagicStick" :disabled="!selection.length" @click="analyzeSelected">
        分析所选
      </el-button>
      <el-button v-if="creatorId" type="primary" plain icon="VideoPlay" @click="analyzeScope('unanalyzed')">
        分析全部未分析
      </el-button>
      <el-button type="success" icon="Collection" :disabled="!selection.length" @click="distillSelected">
        蒸馏所选视频
      </el-button>
      <el-button v-if="creatorId" type="success" plain icon="Opportunity" @click="distillAuto">
        博主一键蒸馏
      </el-button>
      <el-button type="danger" icon="Delete" plain :disabled="!selection.length" @click="removeSelected">删除</el-button>
      <span v-if="selection.length" class="muted">已选 {{ selection.length }} 条</span>
    </div>

    <el-table v-loading="loading" :data="rows" border row-key="id" @selection-change="onSelectionChange">
      <el-table-column type="selection" width="48" align="center" />
      <el-table-column label="封面" width="80" align="center">
        <template #default="{ row }">
          <el-image :src="mediaUrl(row.cover)" class="cover-thumb" fit="cover" lazy @click="drawer.open(row.id)" />
        </template>
      </el-table-column>
      <el-table-column label="标题" min-width="240">
        <template #default="{ row }">
          <el-link :underline="false" class="video-title-link" @click="drawer.open(row.id)"><span class="video-title-text">{{ videoTitle(row) }}</span></el-link>
          <div v-if="row.summary" class="muted video-summary">{{ row.summary }}</div>
        </template>
      </el-table-column>
      <el-table-column v-if="!creatorId" prop="creatorNickname" label="博主" width="120" show-overflow-tooltip />
      <el-table-column label="时长" width="70" align="center">
        <template #default="{ row }">{{ row.imagePost ? '图文' : formatDuration(row.duration) }}</template>
      </el-table-column>
      <el-table-column label="点赞" width="80" align="center">
        <template #default="{ row }">{{ formatCount(row.diggCount) }}</template>
      </el-table-column>
      <el-table-column label="评论 / 收藏" width="110" align="center">
        <template #default="{ row }">{{ formatCount(row.commentCount) }} / {{ formatCount(row.collectCount) }}</template>
      </el-table-column>
      <el-table-column prop="publishTime" label="发布时间" width="160" align="center" />
      <el-table-column label="分析状态" width="100" align="center">
        <template #default="{ row }"><DictTag :dict="analysisStatus" :value="row.analysisStatus" /></template>
      </el-table-column>
      <el-table-column prop="topic" label="主题" width="120" show-overflow-tooltip />
      <el-table-column label="钩子" width="64" align="center">
        <template #default="{ row }">{{ row.hookScore ?? '-' }}</template>
      </el-table-column>
      <el-table-column label="操作" width="230" align="center" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" icon="View" @click="drawer.open(row.id)">查看</el-button>
          <el-button
            link
            type="primary"
            icon="MagicStick"
            :disabled="['queued', 'running'].includes(row.analysisStatus)"
            @click="analyzeIds([row.id])"
          >
            {{ row.analysisStatus === 'done' ? '重新分析' : '分析' }}
          </el-button>
          <el-button link type="danger" icon="Delete" @click="removeOne(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <Pagination v-model:page-num="query.pageNum" v-model:page-size="query.pageSize" :total="total" @change="load" />

    <VideoDrawer ref="drawer" @changed="load(true)" />
    <DistillDialog ref="distillDialog" />
    <VideoImportDialog ref="importDialog" :creator-id="creatorId" @saved="imported" />
  </div>
</template>

<script setup>
import { onMounted, onUnmounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { videoApi } from '@/api'
import { mediaUrl } from '@/utils/request'
import { videoTitle } from '@/utils/videoTitles'
import { analysisStatus, formatCount, formatDuration, options } from '@/utils/dict'
import { confirm, useTable } from '@/utils/useTable'
import { useCreatorOptions } from '@/utils/options'
import Pagination from './Pagination.vue'
import DictTag from './DictTag.vue'
import VideoDrawer from './VideoDrawer.vue'
import DistillDialog from './DistillDialog.vue'
import VideoImportDialog from './VideoImportDialog.vue'

const props = defineProps({
  creatorId: { type: Number, default: undefined },
  creatorName: { type: String, default: '' }
})
const emit = defineEmits(['changed'])

const { creators, loadCreators } = useCreatorOptions()
const { query, dateRange, rows, total, loading, selection, load, search, reset, onSelectionChange, confirmRemove } =
  useTable(videoApi.page, { creatorId: props.creatorId, keyword: '', analysisStatus: '', orderBy: 'publish' })
const drawer = ref()
const distillDialog = ref()
const importDialog = ref()
function imported(id) {
  load(true)
  loadCreators()
  drawer.value.open(id)
  emit('changed')
}

async function analyzeIds(ids) {
  const n = await videoApi.analyze({ scope: 'selected', videoIds: ids })
  ElMessage.success(`已加入分析队列 ${n} 条`)
  load(true)
  emit('changed')
}

function analyzeSelected() {
  analyzeIds(selection.value.map((r) => r.id))
}

async function analyzeScope(scope) {
  if (!(await confirm('将分析该博主所有「未分析」和「分析失败」的视频，会消耗较多模型额度，确定继续吗？', '批量分析', '开始分析'))) return
  const n = await videoApi.analyze({ scope, creatorId: props.creatorId })
  ElMessage.success(`已加入分析队列 ${n} 条`)
  load(true)
  emit('changed')
}

function distillSelected() {
  const list = selection.value
  const creatorIds = new Set(list.map((r) => r.creatorId))
  distillDialog.value.open({
    scope: creatorIds.size === 1 ? 'creator' : 'fusion',
    creatorId: list[0].creatorId,
    creatorName: props.creatorName || list[0].creatorNickname,
    videoIds: list.map((r) => r.id)
  })
}

function distillAuto() {
  distillDialog.value.open({ creatorId: props.creatorId, creatorName: props.creatorName, videoIds: [] })
}

function removeSelected() {
  confirmRemove(videoApi.remove, null, `选中的 ${selection.value.length} 条视频（含分析报告）`).then(() => emit('changed'))
}
function removeOne(row) {
  confirmRemove(videoApi.remove, [row.id], '这条视频（含分析报告）').then(() => emit('changed'))
}

// 有视频在排队或分析时自动刷新
let timer
onMounted(() => {
  if (!props.creatorId) loadCreators()
  load()
  timer = setInterval(() => {
    if (rows.value.some((r) => ['queued', 'running'].includes(r.analysisStatus))) {
      load(true)
      emit('changed')
    }
  }, 4000)
})
onUnmounted(() => clearInterval(timer))

defineExpose({ load })
</script>

<style scoped>
.filter-form .el-form-item {
  margin-right: 14px;
  margin-bottom: 14px;
}
.el-table .el-image {
  cursor: pointer;
}
.video-title-link { justify-content: flex-start; max-width: 100%; text-align: left; vertical-align: top; }
.video-title-link :deep(.el-link__inner) { min-width: 0; }
.video-title-text { display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical; overflow: hidden; overflow-wrap: anywhere; line-height: 1.55; }
.video-summary { margin-top: 5px; overflow: hidden; white-space: nowrap; text-overflow: ellipsis; font-size: 12px; }
</style>
