<template>
  <div class="page">
    <div v-loading="loading" class="panel form-panel">
      <el-form v-if="form" ref="formRef" :model="form" label-width="150px" style="max-width: 720px">
        <el-divider content-position="left">视频分析</el-divider>
        <el-form-item label="同时分析视频数">
          <el-input-number v-model="form.analyzeConcurrency" :min="1" :max="10" />
          <div class="form-tip">同时调用模型分析的视频数量。模型接口有频率限制时调小。</div>
        </el-form-item>
        <el-form-item label="每个视频最多抽帧">
          <el-slider v-model="form.maxFrames" :min="4" :max="100" show-input style="width: 460px" />
          <div class="form-tip">
            开头 3 秒固定抽 4 帧，其余按镜头切换和均匀间隔补齐。帧数越多分析越细，token 消耗也越多。
            实际帧数不会超过模型能力配置里的「单次最多图片」。
          </div>
        </el-form-item>
        <el-form-item label="画面宽度">
          <el-select v-model="form.frameWidth" style="width: 200px">
            <el-option label="480 像素（省 token）" :value="480" />
            <el-option label="720 像素（推荐）" :value="720" />
            <el-option label="1080 像素（看清小字）" :value="1080" />
          </el-select>
        </el-form-item>
        <el-form-item label="语音转写">
          <el-switch v-model="form.sendAudio" active-text="开启" inactive-text="关闭" />
          <div class="form-tip">
            开启后，先由语音转写模型将音轨转成文字，再与画面一起交给视频分析模型。
            请在模型管理中测试音频并选择语音转写用途；未单独选择时，使用当前支持音频的分析模型。
          </div>
        </el-form-item>
        <el-form-item label="最长视频时长">
          <el-select v-model="form.maxVideoSeconds" style="width: 200px">
            <el-option label="3 分钟" :value="180" />
            <el-option label="5 分钟" :value="300" />
            <el-option label="10 分钟" :value="600" />
            <el-option label="15 分钟" :value="900" />
            <el-option label="30 分钟" :value="1800" />
          </el-select>
          <div class="form-tip">超过时长的视频不分析，避免一次消耗过多 token。</div>
        </el-form-item>

        <el-divider content-position="left">抖音拉取</el-divider>
        <el-form-item label="默认最新作品数">
          <el-input-number v-model="form.defaultFetchCount" :min="1" :max="1000" :step="10" />
          <div class="form-tip">添加博主时默认拉取最近多少条作品。</div>
        </el-form-item>
        <el-form-item label="默认最热作品数">
          <el-input-number v-model="form.defaultPopularCount" :min="0" :max="1000" :step="10" />
          <div class="form-tip">按点赞数选取，与最新作品合并去重。最热排行需要扫描博主的可访问作品。</div>
        </el-form-item>
        <el-form-item label="翻页间隔">
          <el-select v-model="form.fetchIntervalMs" style="width: 200px">
            <el-option label="1 秒" :value="1000" />
            <el-option label="1.5 秒（推荐）" :value="1500" />
            <el-option label="3 秒" :value="3000" />
            <el-option label="5 秒（最稳）" :value="5000" />
          </el-select>
          <div class="form-tip">每翻一页作品列表之间的等待时间，间隔越长越不容易触发风控。</div>
        </el-form-item>

        <el-form-item>
          <el-button type="primary" icon="Check" :loading="saving" @click="save">保存</el-button>
          <el-button icon="RefreshLeft" @click="load">还原</el-button>
        </el-form-item>
      </el-form>
    </div>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { settingApi } from '@/api'

const form = ref(null)
const loading = ref(false)
const saving = ref(false)

async function load() {
  loading.value = true
  try {
    form.value = await settingApi.get()
  } finally {
    loading.value = false
  }
}

async function save() {
  saving.value = true
  try {
    form.value = await settingApi.update(form.value)
    ElMessage.success('保存成功')
  } finally {
    saving.value = false
  }
}

onMounted(load)
</script>

<style scoped>
.form-panel {
  padding: 8px 24px 16px;
}
</style>
