<template>
  <el-dialog v-model="visible" title="从抖音分享链接添加作品" width="540px" align-center append-to-body destroy-on-close>
    <el-form label-position="top" @submit.prevent="save">
      <el-form-item label="作品分享链接或完整分享文案" required>
        <el-input v-model="url" type="textarea" :rows="4" placeholder="粘贴抖音视频 / 图文的分享链接，支持短链接" />
      </el-form-item>
      <el-form-item v-if="!creatorId" label="新博主所属赛道（可选）">
        <el-select v-model="trackId" clearable placeholder="已有博主保留原赛道" style="width: 100%">
          <el-option v-for="t in tracks" :key="t.id" :label="t.name" :value="t.id" />
        </el-select>
      </el-form-item>
      <div class="form-tip">只添加这一条作品，重复链接会更新已有记录。支持图文图片与可用的配乐信息；添加和预览不会保存视频文件。</div>
    </el-form>
    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="saving" :disabled="!url.trim()" @click="save">添加作品</el-button>
    </template>
  </el-dialog>
</template>
<script setup>
import { ref } from 'vue'
import { ElMessage } from 'element-plus'
import { videoApi } from '@/api'
import { useTrackOptions } from '@/utils/options'
const props = defineProps({ creatorId: { type: Number, default: undefined } })
const emit = defineEmits(['saved'])
const { tracks, loadTracks } = useTrackOptions()
const visible = ref(false)
const saving = ref(false)
const url = ref('')
const trackId = ref()
async function open() {
  url.value = ''
  trackId.value = undefined
  visible.value = true
  if (!props.creatorId) await loadTracks()
}
async function save() {
  if (!url.value.trim() || saving.value) return
  saving.value = true
  try {
    const id = await videoApi.importWork({ url: url.value, creatorId: props.creatorId, trackId: trackId.value })
    ElMessage.success('作品已添加，可直接预览')
    visible.value = false
    emit('saved', id)
  } finally { saving.value = false }
}
defineExpose({ open })
</script>
