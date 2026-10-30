<template>
  <el-dialog v-model="visible" :title="isEdit ? '编辑博主' : '添加博主'" width="560px" align-center append-to-body destroy-on-close>
    <el-form ref="formRef" :model="form" :rules="rules" label-width="96px">
      <template v-if="!isEdit">
        <el-form-item label="主页链接" prop="url">
          <el-input
            v-model="form.url"
            type="textarea"
            :rows="3"
            placeholder="粘贴博主主页链接或分享口令"
          />
          <div class="form-tip">
            获取方式：抖音 App 打开博主主页 → 右上角「…」→ 分享 → 复制链接；<br />
            或在电脑网页版打开博主主页，复制浏览器地址栏。
          </div>
        </el-form-item>
      </template>
      <el-form-item v-else label="博主">
        <span>{{ form.nickname }}</span>
      </el-form-item>
      <el-form-item label="所属赛道" prop="trackId">
        <el-select v-model="form.trackId" placeholder="请选择赛道" style="width: 100%">
          <el-option v-for="t in tracks" :key="t.id" :label="t.name" :value="t.id">
            <el-tag :color="t.color" effect="dark" size="small" style="border: none">{{ t.name }}</el-tag>
          </el-option>
        </el-select>
        <div v-if="!tracks.length" class="form-tip">
          还没有赛道，请先到 <el-link type="primary" @click="goTracks">赛道分类</el-link> 新建
        </div>
      </el-form-item>
      <el-form-item v-if="!isEdit" label="最新作品" prop="fetchCount">
        <el-input-number v-model="form.fetchCount" :min="1" :max="1000" :step="10" />
        <span class="muted" style="margin-left: 8px">按发布时间选取</span>
      </el-form-item>
      <el-form-item v-if="!isEdit" label="最热作品">
        <el-input-number v-model="form.popularCount" :min="0" :max="1000" :step="10" />
        <div class="form-tip">扫描可访问作品，按点赞数选取；与最新作品合并去重，包含视频和图文。</div>
      </el-form-item>
      <el-form-item label="备注">
        <el-input v-model="form.remark" type="textarea" :rows="2" maxlength="500" show-word-limit />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="save">{{ isEdit ? '保存' : '添加并开始拉取' }}</el-button>
    </template>
  </el-dialog>
</template>

<script setup>
import { computed, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { creatorApi, settingApi } from '@/api'
import { useTrackOptions } from '@/utils/options'

const emit = defineEmits(['saved'])
const router = useRouter()
const { tracks, loadTracks } = useTrackOptions()
const visible = ref(false)
const saving = ref(false)
const formRef = ref()
const form = reactive({})
const isEdit = computed(() => !!form.id)

const rules = {
  url: [{ required: true, message: '请粘贴博主主页链接', trigger: 'blur' }],
  trackId: [{ required: true, message: '请选择赛道', trigger: 'change' }]
}

async function open(row, defaultTrackId) {
  Object.keys(form).forEach((k) => delete form[k])
  if (row) {
    Object.assign(form, { id: row.id, nickname: row.nickname, trackId: row.trackId, remark: row.remark })
  } else {
    const settings = await settingApi.get()
    Object.assign(form, { url: '', trackId: defaultTrackId, fetchCount: settings.defaultFetchCount, popularCount: settings.defaultPopularCount ?? 30, remark: '' })
  }
  await loadTracks()
  visible.value = true
}

async function save() {
  await formRef.value.validate()
  saving.value = true
  try {
    if (isEdit.value) {
      await creatorApi.update({ id: form.id, trackId: form.trackId, remark: form.remark })
      ElMessage.success('保存成功')
    } else {
      await creatorApi.add(form)
      ElMessage.success('已添加，正在后台拉取博主资料和作品')
    }
    visible.value = false
    emit('saved')
  } finally {
    saving.value = false
  }
}

function goTracks() {
  visible.value = false
  router.push('/tracks')
}

defineExpose({ open })
</script>
