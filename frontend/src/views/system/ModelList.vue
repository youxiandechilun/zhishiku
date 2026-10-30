<template>
  <div class="page">
    <div class="panel filter">
      <el-form :model="query" inline @submit.prevent>
        <el-form-item label="供应商名称">
          <el-input v-model="query.name" placeholder="输入名称搜索" clearable style="width: 180px" @keyup.enter="search" />
        </el-form-item>
        <el-form-item label="接口协议">
          <el-select v-model="query.protocol" placeholder="全部" clearable style="width: 190px">
            <el-option v-for="o in options(protocols)" :key="o.value" :label="o.label" :value="o.value" />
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
        <el-button type="primary" icon="Plus" @click="openProvider()">新增供应商</el-button>
        <el-button
          type="danger"
          icon="Delete"
          plain
          :disabled="!selection.length"
          @click="confirmRemove(llmApi.removeProviders, null, '选中的供应商（含其模型）')"
        >
          删除
        </el-button>
        <span class="muted">分别选择视频分析模型和语音转写模型，音轨先转成文字，再与画面一起分析</span>
      </div>
      <div class="model-roles"><span>视频分析 <el-tag :type="activeAnalysis ? 'success' : 'info'" effect="plain">{{ activeAnalysis?.modelId || '未选择' }}</el-tag></span><span>语音转写 <el-tag :type="activeSpeech ? 'primary' : 'info'" effect="plain">{{ activeSpeech?.modelId || '未单独选择' }}</el-tag></span></div>

      <el-table v-loading="loading" :data="rows" border @selection-change="onSelectionChange">
        <el-table-column type="selection" width="48" align="center" />
        <el-table-column prop="name" label="供应商" min-width="140" />
        <el-table-column label="接口协议" width="190" align="center">
          <template #default="{ row }"><DictTag :dict="protocols" :value="row.protocol" /></template>
        </el-table-column>
        <el-table-column prop="baseUrl" label="接口地址" min-width="240" show-overflow-tooltip />
        <el-table-column prop="apiKey" label="密钥" width="170" />
        <el-table-column prop="modelCount" label="模型数" width="80" align="center" />
        <el-table-column label="模型用途" min-width="210">
          <template #default="{ row }">
            <div v-if="row.activeModelName" class="provider-role"><el-tag type="success" size="small">视频分析</el-tag><span>{{ row.activeModelName }}</span></div>
            <div v-if="row.activeAudioModelName" class="provider-role"><el-tag type="primary" size="small">语音转写</el-tag><span>{{ row.activeAudioModelName }}</span></div>
            <span v-if="!row.activeModelName && !row.activeAudioModelName" class="muted">未指定用途</span>
          </template>
        </el-table-column>
        <el-table-column prop="createTime" label="创建时间" width="165" align="center" />
        <el-table-column label="操作" width="230" align="center" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" icon="Cpu" @click="openModels(row)">模型列表</el-button>
            <el-button link type="primary" icon="Edit" @click="openProvider(row)">编辑</el-button>
            <el-button
              link
              type="danger"
              icon="Delete"
              @click="confirmRemove(llmApi.removeProviders, [row.id], `供应商「${row.name}」（含其模型）`)"
            >
              删除
            </el-button>
          </template>
        </el-table-column>
      </el-table>

      <Pagination v-model:page-num="query.pageNum" v-model:page-size="query.pageSize" :total="total" @change="load" />
    </div>

    <!-- 供应商表单 -->
    <el-dialog v-model="pd.visible" :title="pd.form.id ? '编辑供应商' : '新增供应商'" width="560px" align-center append-to-body destroy-on-close>
      <el-form ref="pdRef" :model="pd.form" :rules="pdRules" label-width="90px">
        <el-form-item v-if="!pd.form.id" label="快速选择">
          <el-select v-model="pd.preset" placeholder="选择常见供应商，自动填写地址和协议" style="width: 100%" @change="applyPreset">
            <el-option v-for="p in providerPresets" :key="p.name" :label="p.name" :value="p.name" />
          </el-select>
        </el-form-item>
        <el-form-item label="名称" prop="name">
          <el-input v-model="pd.form.name" placeholder="自己起个名字，方便区分" maxlength="64" />
        </el-form-item>
        <el-form-item label="接口协议" prop="protocol">
          <el-radio-group v-model="pd.form.protocol">
            <el-radio v-for="o in options(protocols)" :key="o.value" :value="o.value">{{ o.label }}</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="接口地址" prop="baseUrl">
          <el-input v-model="pd.form.baseUrl" placeholder="从供应商控制台复制" maxlength="8192" />
          <div class="form-tip">只填域名时会自动补 /v1；带路径的地址（如 /api/v3）原样使用</div>
        </el-form-item>
        <el-form-item label="密钥" prop="apiKey">
          <el-input
            v-model="pd.form.apiKey"
            type="password"
            maxlength="16384"
            show-password
            :placeholder="pd.form.id ? '不修改请留空' : '从供应商控制台复制粘贴'"
          />
        </el-form-item>
        <el-form-item label="指定模型">
          <el-input v-model="pd.form.modelIdsText" type="textarea" :rows="2" placeholder="例如 qwen3.8-omni-flash；多个模型用逗号或换行分隔" />
          <div class="form-tip">填写后只接入这些模型；留空则从供应商获取全部模型。</div>
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="pd.form.remark" type="textarea" :rows="2" maxlength="2000000" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="pd.visible = false">取消</el-button>
        <el-button type="primary" :loading="pd.saving" @click="saveProvider">
          {{ pd.form.id ? '保存' : '保存并获取模型' }}
        </el-button>
      </template>
    </el-dialog>

    <!-- 模型列表 -->
    <el-dialog v-model="md.visible" :title="`${md.provider?.name} 的模型`" width="1240px" align-center append-to-body>
      <div class="toolbar">
        <el-input v-model="md.keyword" placeholder="搜索模型" clearable style="width: 220px" @input="loadModels" />
        <el-button type="primary" icon="Refresh" :loading="md.syncing" @click="syncModels">重新获取模型列表</el-button>
        <el-button type="danger" icon="Delete" plain :disabled="!md.selection.length" @click="removeModels(md.selection.map((m) => m.id))">
          删除
        </el-button>
        <span class="muted">视频分析需要看图能力；语音转写请先通过「测试音频」，两种用途独立选择</span>
      </div>
      <el-table v-loading="md.loading" :data="md.models" border max-height="min(600px, 60vh)" @selection-change="(v) => (md.selection = v)">
        <el-table-column type="selection" width="48" align="center" />
        <el-table-column label="模型" min-width="220">
          <template #default="{ row }">
            <div>{{ row.displayName || row.modelId }}</div>
            <div v-if="row.displayName" class="muted">{{ row.modelId }}</div>
          </template>
        </el-table-column>
        <el-table-column label="看图" width="70" align="center">
          <template #default="{ row }">
            <el-switch v-model="row.supportsVision" size="small" @change="quickUpdate(row)" />
          </template>
        </el-table-column>
        <el-table-column label="听音频" width="76" align="center">
          <template #default="{ row }">
            <el-switch v-model="row.supportsAudio" size="small" @change="quickUpdate(row)" />
          </template>
        </el-table-column>
        <el-table-column label="上下文" width="80" align="center">
          <template #default="{ row }">{{ tokenLabel(row.contextLength) }}</template>
        </el-table-column>
        <el-table-column label="最大输出" width="84" align="center">
          <template #default="{ row }">{{ tokenLabel(row.maxOutputTokens) }}</template>
        </el-table-column>
        <el-table-column label="用途" width="180" align="center">
          <template #default="{ row }">
            <div class="role-choice"><el-tag v-if="row.active" type="success">视频分析</el-tag><el-button v-else size="small" :disabled="!row.supportsVision" @click="activate(row)">设为视频分析</el-button></div>
            <div class="role-choice"><template v-if="row.audioActive"><el-tag type="primary">语音转写</el-tag><el-button link size="small" @click="deactivateSpeech">取消</el-button></template><el-button v-else size="small" :disabled="!row.supportsAudio" @click="activateSpeech(row)">设为语音转写</el-button></div>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="290" align="center" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" icon="Setting" @click="openCap(row)">能力配置</el-button>
            <el-button link type="primary" icon="Connection" :loading="md.testing === `t${row.id}`" @click="test(row, false)">测试</el-button>
            <el-button link type="primary" icon="Microphone" :loading="md.testing === `a${row.id}`" @click="test(row, true)">测试音频</el-button>
            <el-button link type="danger" icon="Delete" @click="removeModels([row.id])">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-dialog>

    <!-- 能力配置 -->
    <el-dialog v-model="cd.visible" title="模型能力配置" width="520px" align-center append-to-body destroy-on-close>
      <el-form :model="cd.form" label-width="110px">
        <el-form-item label="模型">{{ cd.modelId }}</el-form-item>
        <el-form-item label="显示名称">
          <el-input v-model="cd.form.displayName" placeholder="可选，方便识别" maxlength="4096" />
        </el-form-item>
        <el-form-item label="支持看图">
          <el-switch v-model="cd.form.supportsVision" />
          <span class="muted" style="margin-left: 8px">视频分析必须开启</span>
        </el-form-item>
        <el-form-item label="支持听音频">
          <el-switch v-model="cd.form.supportsAudio" />
          <span class="muted" style="margin-left: 8px">可用「测试音频」自动检测</span>
        </el-form-item>
        <el-form-item label="上下文长度">
          <el-select v-model="cd.form.contextLength" style="width: 200px">
            <el-option v-for="c in contextOptions" :key="c" :label="tokenLabel(c)" :value="c" />
          </el-select>
        </el-form-item>
        <el-form-item label="最大输出">
          <el-select v-model="cd.form.maxOutputTokens" style="width: 200px">
            <el-option v-for="c in outputOptions" :key="c" :label="tokenLabel(c)" :value="c" />
          </el-select>
          <div class="form-tip">分析报告和技能都比较长，建议 16K 以上</div>
        </el-form-item>
        <el-form-item label="单次最多图片">
          <el-input-number v-model="cd.form.maxImages" :min="1" :max="200" />
        </el-form-item>
        <el-form-item label="温度">
          <el-slider v-model="cd.form.temperature" :min="0" :max="2" :step="0.1" show-input style="width: 340px" />
          <div class="form-tip">越低越稳定，越高越有创意；部分新模型不支持调节，会自动忽略</div>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="cd.visible = false">取消</el-button>
        <el-button type="primary" @click="saveCap">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { llmApi } from '@/api'
import { contextOptions, options, outputOptions, protocols, providerPresets, tokenLabel } from '@/utils/dict'
import { confirm, useTable } from '@/utils/useTable'
import Pagination from '@/components/Pagination.vue'
import DictTag from '@/components/DictTag.vue'

const { query, dateRange, rows, total, loading, selection, load, search, reset, onSelectionChange, confirmRemove } =
  useTable(llmApi.providerPage, { name: '', protocol: '' })
const activeAnalysis = ref(null), activeSpeech = ref(null)
async function loadRoles() {
  const [analysis, speech] = await Promise.all([llmApi.active(), llmApi.activeAudio()])
  activeAnalysis.value = analysis; activeSpeech.value = speech
}
function specifiedModels(value) { try { return JSON.parse(value || '[]').join('\n') } catch { return '' } }

// ---------- 供应商 ----------
const pdRef = ref()
const pd = reactive({ visible: false, saving: false, preset: '', form: {} })
const pdRules = {
  name: [{ required: true, message: '请填写名称', trigger: 'blur' }],
  protocol: [{ required: true, message: '请选择接口协议', trigger: 'change' }],
  baseUrl: [{ required: true, message: '请填写接口地址', trigger: 'blur' }],
  apiKey: [{ validator: (r, v, cb) => (!pd.form.id && !v ? cb(new Error('请填写密钥')) : cb()), trigger: 'blur' }]
}

function openProvider(row) {
  pd.preset = ''
  pd.form = row
    ? { id: row.id, name: row.name, protocol: row.protocol, baseUrl: row.baseUrl, apiKey: '', remark: row.remark, modelIdsText: specifiedModels(row.modelFilter) }
    : { name: '', protocol: 'chat', baseUrl: '', apiKey: '', remark: '', modelIdsText: '' }
  pd.visible = true
}

function applyPreset(name) {
  const p = providerPresets.find((x) => x.name === name)
  if (!p) return
  pd.form.name = p.name
  pd.form.protocol = p.protocol
  pd.form.baseUrl = p.baseUrl
}

async function saveProvider() {
  await pdRef.value.validate()
  pd.saving = true
  try {
    const data = { ...pd.form, modelIds: pd.form.modelIdsText.split(/[,，\n]/).map(s => s.trim()).filter(Boolean) }
    delete data.modelIdsText
    if (pd.form.id) {
      await llmApi.updateProvider(data)
      ElMessage.success('保存成功')
    } else {
      const n = await llmApi.addProvider(data)
      ElMessage.success(`保存成功，获取到 ${n} 个模型`)
    }
    pd.visible = false
    load()
  } catch {
    // 供应商可能已保存但获取模型失败，刷新列表
    load()
  } finally {
    pd.saving = false
  }
}

// ---------- 模型 ----------
const md = reactive({ visible: false, loading: false, syncing: false, testing: '', provider: null, keyword: '', models: [], selection: [] })

async function openModels(row) {
  md.provider = row
  md.keyword = ''
  md.visible = true
  loadModels()
}

async function loadModels() {
  md.loading = true
  try {
    md.models = await llmApi.models(md.provider.id, md.keyword)
  } finally {
    md.loading = false
  }
}

async function syncModels() {
  md.syncing = true
  try {
    const n = await llmApi.syncModels(md.provider.id)
    ElMessage.success(n ? `新增 ${n} 个模型` : '没有新模型')
    loadModels()
    load()
  } finally {
    md.syncing = false
  }
}

async function quickUpdate(row) {
  await llmApi.updateModel({ id: row.id, supportsVision: row.supportsVision, supportsAudio: row.supportsAudio })
}

async function activate(row) {
  await llmApi.activate(row.id)
  ElMessage.success(`已启用 ${row.displayName || row.modelId}`)
  loadModels()
  load()
  loadRoles()
}

async function activateSpeech(row) {
  await llmApi.activateAudio(row.id)
  ElMessage.success(`已选择语音转写模型 ${row.displayName || row.modelId}`)
  loadModels(); load(); loadRoles()
}
async function deactivateSpeech() {
  await llmApi.deactivateAudio()
  ElMessage.success('已取消独立语音转写模型')
  loadModels(); load(); loadRoles()
}

async function test(row, audio) {
  md.testing = (audio ? 'a' : 't') + row.id
  try {
    const r = await (audio ? llmApi.testAudio(row.id) : llmApi.test(row.id))
    ElMessageBox.alert(`${r.message}\n\n耗时 ${(r.costMs / 1000).toFixed(1)} 秒`, r.success ? '测试成功' : '测试失败', {
      type: r.success ? 'success' : 'error',
      confirmButtonText: '知道了'
    })
    if (audio) {
      loadModels()
    }
  } finally {
    md.testing = ''
  }
}

async function removeModels(ids) {
  if (!ids.length) return
  if (!(await confirm(`确定删除选中的 ${ids.length} 个模型吗？`, '删除确认', '删除'))) return
  await llmApi.removeModels(ids)
  ElMessage.success('删除成功')
  loadModels()
  load()
}

// ---------- 能力配置 ----------
const cd = reactive({ visible: false, modelId: '', form: {} })

function openCap(row) {
  cd.modelId = row.modelId
  cd.form = {
    id: row.id,
    displayName: row.displayName,
    supportsVision: row.supportsVision,
    supportsAudio: row.supportsAudio,
    contextLength: row.contextLength,
    maxOutputTokens: row.maxOutputTokens,
    maxImages: row.maxImages,
    temperature: row.temperature
  }
  cd.visible = true
}

async function saveCap() {
  await llmApi.updateModel(cd.form)
  ElMessage.success('保存成功')
  cd.visible = false
  loadModels()
}

onMounted(() => {
  load()
  loadRoles()
})
</script>

<style scoped>
.model-roles { display: flex; flex-wrap: wrap; gap: 12px 24px; margin: 0 0 18px; font-size: 13px; color: #737780; }
.model-roles > span { display: inline-flex; align-items: center; gap: 8px; }
.provider-role { display: flex; align-items: center; gap: 7px; margin: 4px 0; font-size: 12px; }
.provider-role > span:last-child { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.role-choice { display: flex; align-items: center; justify-content: center; gap: 5px; margin: 6px 0; }
</style>
