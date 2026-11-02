<template>
  <div class="page">
    <div class="panel filter">
      <el-form :model="query" inline @submit.prevent>
        <el-form-item label="昵称">
          <el-input v-model="query.name" placeholder="输入昵称搜索" clearable style="width: 180px" @keyup.enter="search" />
        </el-form-item>
        <el-form-item label="登录状态">
          <el-select v-model="query.status" placeholder="全部" clearable style="width: 120px">
            <el-option v-for="o in options(accountStatus)" :key="o.value" :label="o.label" :value="o.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="是否启用">
          <el-select v-model="query.enabled" placeholder="全部" clearable style="width: 110px">
            <el-option label="已启用" :value="true" />
            <el-option label="已停用" :value="false" />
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
        <el-button type="primary" icon="Plus" @click="openLogin">扫码添加账号</el-button>
        <el-button icon="CircleCheck" plain :disabled="!selection.length" @click="setEnabled(true)">启用</el-button>
        <el-button icon="CircleClose" plain :disabled="!selection.length" @click="setEnabled(false)">停用</el-button>
        <el-button type="danger" icon="Delete" plain :disabled="!selection.length" @click="confirmRemove(accountApi.remove)">
          删除
        </el-button>
        <span class="muted">拉取视频时会在已启用且登录有效的账号之间轮流使用，均摊请求压力。建议使用小号。</span>
      </div>

      <el-table v-loading="loading" :data="rows" border @selection-change="onSelectionChange">
        <el-table-column type="selection" width="48" align="center" />
        <el-table-column label="账号" min-width="180">
          <template #default="{ row }">
            <div style="display: flex; align-items: center; gap: 10px">
              <el-avatar :size="36" :src="mediaUrl(row.avatar)">{{ row.name?.slice(0, 1) }}</el-avatar>
              <span>{{ row.name }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="登录状态" width="100" align="center">
          <template #default="{ row }"><DictTag :dict="accountStatus" :value="row.status" /></template>
        </el-table-column>
        <el-table-column label="启用" width="80" align="center">
          <template #default="{ row }">
            <el-switch :model-value="row.enabled" @change="(v) => toggle(row, v)" />
          </template>
        </el-table-column>
        <el-table-column prop="useCount" label="使用次数" width="90" align="center" />
        <el-table-column prop="lastUsedTime" label="最近使用" width="165" align="center" />
        <el-table-column prop="lastError" label="最近错误" min-width="200" show-overflow-tooltip />
        <el-table-column prop="createTime" label="添加时间" width="165" align="center" />
        <el-table-column label="操作" width="240" align="center" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" icon="Connection" :loading="checking === row.id" @click="check(row)">检测登录</el-button>
            <el-button link type="primary" icon="Refresh" @click="openLogin">重新扫码</el-button>
            <el-button link type="danger" icon="Delete" @click="confirmRemove(accountApi.remove, [row.id], `账号「${row.name}」`)">
              删除
            </el-button>
          </template>
        </el-table-column>
      </el-table>

      <Pagination v-model:page-num="query.pageNum" v-model:page-size="query.pageSize" :total="total" @change="load" />
    </div>

    <DouyinLoginDialog v-model="loginVisible" @success="load" />
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import { accountApi } from '@/api'
import { mediaUrl } from '@/utils/request'
import { accountStatus, options } from '@/utils/dict'
import { useTable } from '@/utils/useTable'
import Pagination from '@/components/Pagination.vue'
import DictTag from '@/components/DictTag.vue'
import DouyinLoginDialog from '@/components/DouyinLoginDialog.vue'

const { query, dateRange, rows, total, loading, selection, load, search, reset, onSelectionChange, confirmRemove } =
  useTable(accountApi.page, { name: '', status: '', enabled: undefined })
const checking = ref(null)

async function setEnabled(enabled) {
  await accountApi.setEnabled(selection.value.map((r) => r.id), enabled)
  ElMessage.success(enabled ? '已启用' : '已停用')
  load()
}

async function toggle(row, v) {
  await accountApi.setEnabled([row.id], v)
  row.enabled = v
}

async function check(row) {
  checking.value = row.id
  try {
    const r = await accountApi.check(row.id)
    ElMessage[r.status === 'valid' ? 'success' : 'warning'](r.status === 'valid' ? '登录有效' : '登录已失效，请重新扫码')
    load()
  } finally {
    checking.value = null
  }
}

const loginVisible = ref(false)

function openLogin() {
  loginVisible.value = true
}

onMounted(load)
</script>
