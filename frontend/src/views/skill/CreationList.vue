<template>
  <div class="page">
    <div class="panel filter">
      <el-form :model="query" inline @submit.prevent>
        <el-form-item label="关键词">
          <el-input v-model="query.keyword" placeholder="选题 / 技能名称" clearable style="width: 200px" @keyup.enter="search" />
        </el-form-item>
        <el-form-item label="使用技能">
          <el-select v-model="query.skillId" placeholder="全部技能" clearable filterable style="width: 200px">
            <el-option v-for="s in skills" :key="s.id" :label="s.name" :value="s.id" />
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
        <el-button type="primary" icon="Plus" @click="router.push('/skills')">去技能库创作</el-button>
        <el-button type="danger" icon="Delete" plain :disabled="!selection.length" @click="confirmRemove(creationApi.remove)">
          删除
        </el-button>
      </div>

      <el-table v-loading="loading" :data="rows" border @selection-change="onSelectionChange">
        <el-table-column type="selection" width="48" align="center" />
        <el-table-column type="index" label="序号" width="60" align="center" />
        <el-table-column label="选题" min-width="220">
          <template #default="{ row }">
            <el-link type="primary" @click="view(row)">{{ row.topic }}</el-link>
          </template>
        </el-table-column>
        <el-table-column label="使用技能" min-width="180">
          <template #default="{ row }">
            <el-link @click="router.push(`/skills/${row.skillId}`)">{{ row.skillName }}</el-link>
          </template>
        </el-table-column>
        <el-table-column prop="creatorNickname" label="博主" width="130" />
        <el-table-column prop="requirement" label="补充要求" min-width="200" show-overflow-tooltip />
        <el-table-column prop="createTime" label="创建时间" width="170" align="center" />
        <el-table-column label="操作" width="150" align="center" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" icon="View" @click="view(row)">查看</el-button>
            <el-button link type="danger" icon="Delete" @click="confirmRemove(creationApi.remove, [row.id], '这条创作记录')">
              删除
            </el-button>
          </template>
        </el-table-column>
      </el-table>

      <Pagination v-model:page-num="query.pageNum" v-model:page-size="query.pageSize" :total="total" @change="load" />
    </div>

    <el-dialog v-model="detail.visible" :title="detail.data?.topic || '创作详情'" width="960px" align-center append-to-body>
      <div v-if="detail.data">
        <div class="toolbar">
          <span class="muted">使用技能：{{ detail.data.skillName }} ｜ {{ detail.data.createTime }}</span>
          <div class="spacer" />
          <el-button icon="CopyDocument" @click="copy">复制全文</el-button>
        </div>
        <el-alert v-if="detail.data.requirement" :title="`补充要求：${detail.data.requirement}`" type="info" :closable="false" style="margin-bottom: 12px" />
        <MarkdownView :content="detail.data.content" />
      </div>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { creationApi } from '@/api'
import { useTable } from '@/utils/useTable'
import { useSkillOptions } from '@/utils/options'
import Pagination from '@/components/Pagination.vue'
import MarkdownView from '@/components/MarkdownView.vue'

const router = useRouter()
const { skills, loadSkills } = useSkillOptions()
const { query, dateRange, rows, total, loading, selection, load, search, reset, onSelectionChange, confirmRemove } =
  useTable(creationApi.page, { keyword: '', skillId: undefined })
const detail = reactive({ visible: false, data: null })

async function view(row) {
  detail.data = await creationApi.detail(row.id)
  detail.visible = true
}

async function copy() {
  await navigator.clipboard.writeText(detail.data.content)
  ElMessage.success('已复制')
}

onMounted(() => {
  loadSkills()
  load()
})
</script>
