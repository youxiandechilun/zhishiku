<template>
  <div class="page">
    <div class="panel filter">
      <el-form :model="query" inline @submit.prevent>
        <el-form-item label="赛道名称">
          <el-input v-model="query.name" placeholder="输入名称搜索" clearable style="width: 200px" @keyup.enter="search" />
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
        <el-button type="primary" icon="Plus" @click="openDialog()">新增赛道</el-button>
        <el-button type="danger" icon="Delete" plain :disabled="!selection.length" @click="confirmRemove(trackApi.remove)">
          删除
        </el-button>
        <span class="muted">删除赛道后，其下的博主会变为「未分类」，不会被删除</span>
      </div>

      <el-table v-loading="loading" :data="rows" border @selection-change="onSelectionChange">
        <el-table-column type="selection" width="48" align="center" />
        <el-table-column type="index" label="序号" width="60" align="center" />
        <el-table-column label="赛道名称" min-width="140">
          <template #default="{ row }">
            <el-tag :color="row.color" effect="dark" style="border: none">{{ row.name }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="description" label="说明" min-width="220" show-overflow-tooltip />
        <el-table-column label="博主数" width="100" align="center">
          <template #default="{ row }">
            <el-link type="primary" @click="router.push({ path: '/creators', query: { trackId: row.id } })">
              {{ row.creatorCount }}
            </el-link>
          </template>
        </el-table-column>
        <el-table-column prop="skillCount" label="技能数" width="100" align="center" />
        <el-table-column prop="sort" label="排序" width="80" align="center" />
        <el-table-column prop="createTime" label="创建时间" width="170" align="center" />
        <el-table-column label="操作" width="235" align="center" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" icon="Edit" @click="openDialog(row)">编辑</el-button>
            <el-button link type="success" icon="Collection" @click="composeDialog.open({ scope: 'track', trackId: row.id })">蒸馏赛道</el-button>
            <el-button link type="danger" icon="Delete" @click="confirmRemove(trackApi.remove, [row.id], `赛道「${row.name}」`)">
              删除
            </el-button>
          </template>
        </el-table-column>
      </el-table>

      <Pagination v-model:page-num="query.pageNum" v-model:page-size="query.pageSize" :total="total" @change="load" />
    </div>

    <el-dialog v-model="dialog.visible" :title="dialog.form.id ? '编辑赛道' : '新增赛道'" width="480px" align-center append-to-body destroy-on-close>
      <el-form ref="formRef" :model="dialog.form" :rules="rules" label-width="80px">
        <el-form-item label="赛道名称" prop="name">
          <el-input v-model="dialog.form.name" placeholder="例如：知识口播、美食探店、职场成长" maxlength="64" show-word-limit />
        </el-form-item>
        <el-form-item label="标签颜色">
          <el-color-picker v-model="dialog.form.color" :predefine="colors" />
        </el-form-item>
        <el-form-item label="排序">
          <el-input-number v-model="dialog.form.sort" :min="0" :max="999" />
          <span class="muted" style="margin-left: 8px">数字越小越靠前</span>
        </el-form-item>
        <el-form-item label="说明">
          <el-input v-model="dialog.form.description" type="textarea" :rows="3" maxlength="500" show-word-limit />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="dialog.saving" @click="save">保存</el-button>
      </template>
    </el-dialog>
    <SkillComposeDialog ref="composeDialog" />
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { trackApi } from '@/api'
import { useTable } from '@/utils/useTable'
import Pagination from '@/components/Pagination.vue'
import SkillComposeDialog from '@/components/SkillComposeDialog.vue'

const router = useRouter()
const { query, dateRange, rows, total, loading, selection, load, search, reset, onSelectionChange, confirmRemove } =
  useTable(trackApi.page, { name: '' })

const colors = ['#409EFF', '#67C23A', '#E6A23C', '#F56C6C', '#909399', '#9B59B6', '#1ABC9C', '#FF7A45', '#2F54EB']
const formRef = ref()
const composeDialog = ref()
const dialog = reactive({ visible: false, saving: false, form: {} })
const rules = { name: [{ required: true, message: '请填写赛道名称', trigger: 'blur' }] }

function openDialog(row) {
  dialog.form = row
    ? { id: row.id, name: row.name, description: row.description, color: row.color, sort: row.sort }
    : { name: '', description: '', color: '#409EFF', sort: 0 }
  dialog.visible = true
}

async function save() {
  await formRef.value.validate()
  dialog.saving = true
  try {
    await (dialog.form.id ? trackApi.update(dialog.form) : trackApi.add(dialog.form))
    ElMessage.success('保存成功')
    dialog.visible = false
    load()
  } finally {
    dialog.saving = false
  }
}

onMounted(load)
</script>
