<template>
  <div class="skill-page">
    <div class="panel tree-panel">
      <div class="tree-title">
        <span>赛道 / 博主</span>
        <el-button link type="primary" @click="selectNode(null)">全部</el-button>
      </div>
      <el-tree
        :data="tree"
        :props="{ label: 'label', children: 'children' }"
        node-key="key"
        default-expand-all
        highlight-current
        :expand-on-click-node="false"
        @node-click="selectNode"
      >
        <template #default="{ data }">
          <div class="tree-node">
            <el-avatar v-if="data.type === 'creator'" :size="20" :src="mediaUrl(data.avatar)">
              {{ data.label?.slice(0, 1) }}
            </el-avatar>
            <span v-else class="dot" :style="{ background: data.color }" />
            <span class="label">{{ data.label }}</span>
            <span class="count">{{ data.skillCount }}</span>
          </div>
        </template>
      </el-tree>
    </div>

    <div class="page main-col">
      <div class="panel filter">
        <el-form :model="query" inline @submit.prevent>
          <el-form-item label="关键词">
            <el-input v-model="query.keyword" placeholder="名称 / 简介 / 标签" clearable style="width: 180px" @keyup.enter="search" />
          </el-form-item>
          <el-form-item label="赛道">
            <el-select v-model="query.trackId" placeholder="全部赛道" clearable style="width: 140px">
              <el-option v-for="t in tracks" :key="t.id" :label="t.name" :value="t.id" />
              <el-option label="未分类" :value="-1" />
            </el-select>
          </el-form-item>
          <el-form-item label="博主">
            <el-select v-model="query.creatorId" placeholder="全部博主" clearable filterable style="width: 150px">
              <el-option v-for="c in creators" :key="c.id" :label="c.nickname" :value="c.id" />
            </el-select>
          </el-form-item>
          <el-form-item label="类型">
            <el-select v-model="query.scope" clearable placeholder="全部 Skill" style="width: 140px">
              <el-option v-for="(s, key) in skillScope" :key="key" :label="s.label" :value="key" />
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
          <el-button type="primary" icon="MagicStick" @click="composeDialog.open({ scope: 'creator', creatorId: query.creatorId })">博主一键蒸馏</el-button>
          <el-button type="success" plain icon="Collection" @click="composeDialog.open({ scope: 'track', trackId: query.trackId > 0 ? query.trackId : undefined })">赛道蒸馏</el-button>
          <el-button type="warning" icon="Connection" @click="composeSelected">自由蒸馏{{ selection.length ? `（已选 ${selection.length}）` : '' }}</el-button>
          <el-button type="danger" icon="Delete" plain :disabled="!selection.length" @click="removeSelected">删除</el-button>
          <el-button v-if="selection.length" link @click="skillTable.clearSelection()">清空所选</el-button>
          <span class="muted">可跨页、跨博主、跨赛道勾选 Skill，继续融合蒸馏</span>
        </div>

        <el-table ref="skillTable" v-loading="loading" :data="rows" border row-key="id" @selection-change="onSelectionChange">
          <el-table-column type="selection" width="48" align="center" reserve-selection />
          <el-table-column label="技能名称" min-width="200">
            <template #default="{ row }">
              <el-link type="primary" @click="router.push(`/skills/${row.id}`)">{{ row.name }}</el-link>
              <div style="margin-top: 5px"><DictTag :dict="skillScope" :value="row.scope || 'focused'" /></div>
              <div class="muted ellipsis-2" style="margin-top: 4px">{{ row.description }}</div>
            </template>
          </el-table-column>
          <el-table-column label="标签" min-width="160">
            <template #default="{ row }">
              <el-tag v-for="t in parseTags(row.tags)" :key="t" size="small" effect="plain" style="margin: 2px">{{ t }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="博主" width="140">
            <template #default="{ row }">
              <div style="display: flex; align-items: center; gap: 6px">
                <el-avatar v-if="row.creatorId" :size="24" :src="mediaUrl(row.creatorAvatar)">{{ row.creatorNickname?.slice(0, 1) }}</el-avatar>
                <span>{{ row.creatorNickname || (row.scope === 'track' ? '赛道综合' : '自由融合') }}</span>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="赛道" width="110" align="center">
            <template #default="{ row }">
              <el-tag v-if="row.trackName" :color="row.trackColor" effect="dark" size="small" style="border: none">
                {{ row.trackName }}
              </el-tag>
              <el-tag v-else type="info" size="small">未分类</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="来源" width="110" align="center">
            <template #default="{ row }">{{ row.videoCount }} 条视频<br />{{ row.sourceSkillCount || 0 }} 份 Skill</template>
          </el-table-column>
          <el-table-column prop="createTime" label="创建时间" width="165" align="center" />
          <el-table-column label="操作" width="250" align="center" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" icon="View" @click="router.push(`/skills/${row.id}`)">查看</el-button>
              <el-button link type="success" icon="MagicStick" @click="createDialog.open(row)">用它创作</el-button>
              <el-button link type="primary" icon="Download" @click="download(row)">导出</el-button>
              <el-button link type="danger" icon="Delete" @click="removeOne(row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>

        <Pagination v-model:page-num="query.pageNum" v-model:page-size="query.pageSize" :total="total" @change="load" />
      </div>
    </div>
    <CreateDialog ref="createDialog" />
    <SkillComposeDialog ref="composeDialog" @submitted="afterCompose" />
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { skillApi } from '@/api'
import { mediaUrl } from '@/utils/request'
import { parseTags, skillScope } from '@/utils/dict'
import { useTable } from '@/utils/useTable'
import { useCreatorOptions, useTrackOptions } from '@/utils/options'
import Pagination from '@/components/Pagination.vue'
import CreateDialog from '@/components/CreateDialog.vue'
import SkillComposeDialog from '@/components/SkillComposeDialog.vue'
import DictTag from '@/components/DictTag.vue'

const router = useRouter()
const { tracks, loadTracks } = useTrackOptions()
const { creators, loadCreators } = useCreatorOptions()
const { query, dateRange, rows, total, loading, selection, load, search, reset, onSelectionChange, confirmRemove } =
  useTable(skillApi.page, { keyword: '', trackId: undefined, creatorId: undefined, scope: undefined })
const tree = ref([])
const createDialog = ref()
const composeDialog = ref()
const skillTable = ref()
function composeSelected() { composeDialog.value.open({ scope: 'fusion', videoScope: 'selected', skillIds: selection.value.map(s => s.id) }) }
function afterCompose() { loadTree(); load(true) }

async function loadTree() {
  const data = await skillApi.tree()
  // el-tree 需要唯一 key：赛道与博主的 ID 可能重复
  const withKey = (n) => ({ ...n, key: `${n.type}-${n.id}`, children: (n.children || []).map(withKey) })
  tree.value = data.map(withKey)
}

function selectNode(node) {
  if (node?.type === 'skill') return router.push(`/skills/${node.id}`)
  query.scope = node?.type === 'scope' ? node.scope : undefined
  query.trackId = node?.type === 'track' ? node.id : undefined
  query.creatorId = node?.type === 'creator' ? node.id : undefined
  search()
}

function download(row) {
  window.open(skillApi.exportUrl(row.id), '_blank')
}

async function afterRemove() {
  loadTree()
}
function removeSelected() {
  confirmRemove(skillApi.remove, null, `选中的 ${selection.value.length} 项技能`).then(afterRemove)
}
function removeOne(row) {
  confirmRemove(skillApi.remove, [row.id], `技能「${row.name}」`).then(afterRemove)
}

onMounted(() => {
  loadTracks()
  loadCreators()
  loadTree()
  load()
})
</script>

<style scoped>
.skill-page {
  display: flex;
  gap: 12px;
  align-items: flex-start;
}
.tree-panel {
  width: 240px;
  flex-shrink: 0;
  padding-bottom: 16px;
}
.tree-title {
  display: flex;
  justify-content: space-between;
  align-items: center;
  font-weight: 600;
  margin-bottom: 8px;
}
.tree-node {
  display: flex;
  align-items: center;
  gap: 6px;
  flex: 1;
  min-width: 0;
  padding-right: 6px;
}
.tree-node .label {
  flex: 1;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.tree-node .count {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}
.dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
}
.main-col {
  flex: 1;
  min-width: 0;
}
:deep(.el-tree-node__content) {
  height: 32px;
}
@media(max-width: 900px) { .skill-page { flex-direction: column; } .tree-panel { width: 100%; } .main-col { width: 100%; } }
</style>
