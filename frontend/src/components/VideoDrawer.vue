<template>
  <el-dialog v-model="visible" width="1100px" title="作品详情" align-center append-to-body destroy-on-close>
    <div v-if="video" v-loading="loading" class="video-detail">
      <div class="top" :class="{ 'is-landscape': mediaRatio >= 1 }">
        <div class="player" :style="{ '--media-ratio': mediaRatio }">
          <video
            v-if="!video.imagePost"
            :key="`${video.id}-${mediaVersion}`"
            :src="video.localPath ? mediaUrl(video.localPath) : streamUrl('video')"
            :poster="mediaUrl(video.cover)"
            preload="metadata"
            controls
            @loadedmetadata="updateMediaRatio"
            @error="mediaError = '在线地址暂时不可播放，可刷新地址或在抖音中打开。'"
          />
          <el-image v-else :key="`${video.id}-${imageIndex}-${mediaVersion}`" :src="imageUrls[imageIndex] || mediaUrl(video.cover)"
            :preview-src-list="imageUrls" :initial-index="imageIndex" preview-teleported fit="contain" class="cover" @load="updateMediaRatio">
            <template #error><div class="no-cover">图片暂时不可用</div></template>
          </el-image>
          <div v-if="video.imagePost && imageUrls.length" class="gallery-nav">
            <el-button size="small" :disabled="imageIndex === 0" @click="imageIndex--">上一张</el-button>
            <span>{{ imageIndex + 1 }} / {{ imageUrls.length }}</span>
            <el-button size="small" :disabled="imageIndex >= imageUrls.length - 1" @click="imageIndex++">下一张</el-button>
          </div>
          <div class="preview-tip">{{ video.imagePost ? '图文在线预览' : '视频可直接播放，无需先分析' }}</div>
          <el-alert v-if="mediaError" :title="mediaError" type="warning" :closable="false" />
          <el-button v-if="mediaError" size="small" :loading="refreshing" @click="refreshPlayback(true)">刷新播放地址</el-button>
        </div>
        <div class="meta">
          <div class="title">{{ videoTitle(video) }}</div>
          <details v-if="video.title && video.title !== videoTitle(video)" class="original-caption">
            <summary>查看完整原始文案 · {{ Array.from(video.title).length }} 字</summary>
            <p>{{ video.title }}</p>
          </details>
          <el-descriptions :column="2" size="small" border>
            <el-descriptions-item label="博主">{{ video.creatorNickname }}</el-descriptions-item>
            <el-descriptions-item label="类型">{{ video.imagePost ? '图文' : '视频' }}</el-descriptions-item>
            <el-descriptions-item label="时长">{{ formatDuration(video.duration) }}</el-descriptions-item>
            <el-descriptions-item label="发布时间">{{ video.publishTime || '-' }}</el-descriptions-item>
            <el-descriptions-item label="点赞">{{ formatCount(video.diggCount) }}</el-descriptions-item>
            <el-descriptions-item label="评论">{{ formatCount(video.commentCount) }}</el-descriptions-item>
            <el-descriptions-item label="收藏">{{ formatCount(video.collectCount) }}</el-descriptions-item>
            <el-descriptions-item label="分享">{{ formatCount(video.shareCount) }}</el-descriptions-item>
            <el-descriptions-item label="分析状态">
              <DictTag :dict="analysisStatus" :value="video.analysisStatus" />
            </el-descriptions-item>
            <el-descriptions-item label="钩子强度">{{ analysis?.hookScore ?? '-' }}</el-descriptions-item>
          </el-descriptions>
          <div v-if="music.title || music.urls?.length" class="music">
            <div>配乐：{{ music.title || '作品原声' }}<span v-if="music.author"> · {{ music.author }}</span></div>
            <audio v-if="music.urls?.length" :key="`${video.id}-${mediaVersion}`" :src="streamUrl('music')" controls preload="none"
              @error="musicError = '配乐暂时无法播放，可在抖音作品页收听。'" />
            <div v-if="musicError" class="form-tip">{{ musicError }}</div>
            <div class="form-tip">配乐来自作品的音乐信息；视频中的完整对白与混音请播放视频收听。</div>
          </div>
          <div v-else-if="refreshing" class="form-tip">正在获取配乐信息…</div>
          <div class="actions">
            <el-button
              type="primary"
              icon="MagicStick"
              :disabled="['queued', 'running'].includes(video.analysisStatus)"
              @click="reanalyze"
            >
              {{ analysis ? '重新分析' : '开始分析' }}
            </el-button>
            <el-button v-if="analysis" type="success" icon="Collection" @click="distill">
              提炼到知识库
            </el-button>
            <el-button icon="Link" @click="openDouyin">在抖音中打开</el-button>
          </div>
          <div v-if="skills.length" class="skills">
            <span class="muted">已被以下技能引用：</span>
            <el-tag
              v-for="s in skills"
              :key="s.id"
              type="success"
              class="clickable"
              @click="router.push(`/skills/${s.id}`)"
            >
              {{ s.name }}
            </el-tag>
          </div>
        </div>
      </div>

      <el-divider content-position="left">分析报告</el-divider>
      <template v-if="analysis">
        <div class="report-meta">
          <el-tag v-for="t in parseTags(analysis.tags)" :key="t" size="small" effect="plain">{{ t }}</el-tag>
          <span class="muted">
            模型：{{ analysis.modelName }} ｜ 画面 {{ analysis.frameCount }} 张 ｜
            {{ audioLabel }} ｜ {{ analysis.createTime }}
          </span>
          <span v-if="analysis.audioModelName" class="muted">语音转写：{{ analysis.audioModelName }}</span>
        </div>
        <el-alert v-if="['unavailable', 'unrecognized'].includes(analysis.audioStatus)" type="warning" :closable="false"
          title="本报告未取得口播转写，字幕整理不能代表完整对白。请先接通可用的语音识别能力，再重新分析。" show-icon />
        <el-collapse v-if="analysis.transcript" class="transcript-source">
          <el-collapse-item title="查看音频识别原文">
            <pre>{{ analysis.transcript }}</pre>
          </el-collapse-item>
        </el-collapse>
        <MarkdownView :content="analysis.content" />
      </template>
      <el-empty v-else description="还没有分析报告" />
    </div>
  </el-dialog>
  <DistillDialog ref="distillDialog" @submitted="emit('changed')" />
</template>

<script setup>
import { computed, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { videoApi } from '@/api'
import { mediaUrl } from '@/utils/request'
import { videoTitle } from '@/utils/videoTitles'
import { analysisStatus, formatCount, formatDuration, parseTags } from '@/utils/dict'
import MarkdownView from './MarkdownView.vue'
import DictTag from './DictTag.vue'
import DistillDialog from './DistillDialog.vue'

const emit = defineEmits(['changed'])
const router = useRouter()
const visible = ref(false)
const loading = ref(false)
const video = ref(null)
const analysis = ref(null)
const skills = ref([])
const distillDialog = ref()
const mediaRatio = ref(9 / 16)
const mediaVersion = ref(0)
const playback = ref(null)
const imageIndex = ref(0)
const mediaError = ref('')
const musicError = ref('')
const refreshing = ref(false)
let openVersion = 0
const music = computed(() => playback.value?.music || parseJson(video.value?.musicInfo, {}))
const imageUrls = computed(() => {
  const count = playback.value?.imageCount ?? parseJson(video.value?.mediaUrls, []).length
  return video.value?.imagePost ? Array.from({ length: count }, (_, i) => streamUrl('image', i)) : []
})
const audioLabel = computed(() => ({
  recognized: '已识别语音', no_speech: '已核验音轨，无可辨认语音',
  unavailable: '语音通道不可用，仅整理画面字幕', no_audio: '素材无音轨',
  not_requested: '未开启音频识别', unrecognized: '音轨未能识别'
}[analysis.value?.audioStatus] || (analysis.value?.usedAudio ? '已发送音轨，旧报告未验证转写' : '未使用音轨')))

function parseJson(value, fallback) {
  try { return JSON.parse(value || '') || fallback } catch { return fallback }
}
function streamUrl(kind, index = 0) {
  return `/api/videos/${video.value?.id}/media?kind=${kind}&index=${index}&v=${mediaVersion.value}`
}
watch(visible, (value) => { if (!value) openVersion++ })

async function open(id) {
  const version = ++openVersion
  visible.value = true
  loading.value = true
  playback.value = null
  imageIndex.value = 0
  mediaError.value = ''
  musicError.value = ''
  try {
    const d = await videoApi.detail(id)
    if (version !== openVersion) return
    if (video.value?.id !== d.video.id) mediaRatio.value = 9 / 16
    video.value = d.video
    analysis.value = d.analysis
    skills.value = d.skills || []
    refreshPlayback(false, version)
  } finally {
    if (version === openVersion) loading.value = false
  }
}

async function refreshPlayback(force = true, version = openVersion) {
  const id = video.value.id
  refreshing.value = true
  try {
    const result = await videoApi.playback(id, force)
    if (version !== openVersion || video.value?.id !== id) return
    playback.value = result
    if (force) {
      mediaVersion.value++
      mediaError.value = ''
      musicError.value = ''
    }
  } catch {
    // 在线视频仍可使用已存地址；配乐元数据不可用不影响查看报告。
    if (force && version === openVersion) mediaError.value = '刷新失败，请在抖音中打开作品。'
  } finally {
    if (version === openVersion) refreshing.value = false
  }
}

function updateMediaRatio(event) {
  const media = event.target
  const width = media.videoWidth || media.naturalWidth
  const height = media.videoHeight || media.naturalHeight
  if (width > 0 && height > 0) mediaRatio.value = width / height
}

async function reanalyze() {
  await videoApi.analyze({ scope: 'selected', videoIds: [video.value.id] })
  ElMessage.success('已加入分析队列')
  video.value.analysisStatus = 'queued'
  emit('changed')
}

function distill() {
  distillDialog.value.open({
    creatorId: video.value.creatorId,
    creatorName: video.value.creatorNickname,
    videoIds: [video.value.id]
  })
}

function openDouyin() {
  window.open(`https://www.douyin.com/${video.value.imagePost ? 'note' : 'video'}/${video.value.awemeId}`, '_blank', 'noopener,noreferrer')
}

defineExpose({ open })
</script>

<style scoped>
.top {
  display: grid;
  grid-template-columns: minmax(0, 270px) minmax(0, 1fr);
  align-items: start;
  gap: 20px;
}
.top.is-landscape {
  grid-template-columns: minmax(0, 1fr);
}
.player {
  width: min(100%, calc(70vh * var(--media-ratio)));
  max-width: 270px;
  justify-self: center;
}
.is-landscape .player {
  max-width: 100%;
}
.player video,
.player .cover {
  display: block;
  width: 100%;
  height: auto;
  aspect-ratio: var(--media-ratio);
  border-radius: 8px;
  background: #000;
  object-fit: contain;
}
.no-cover {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #999;
}
.meta {
  flex: 1;
  min-width: 0;
}
.meta .title {
  font-size: 15px;
  font-weight: 600;
  margin-bottom: 12px;
  line-height: 1.6;
  overflow-wrap: anywhere;
}
.actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin: 16px 0;
}
.original-caption { margin: -3px 0 16px; color: #737780; font-size: 12px; }
.original-caption summary { cursor: pointer; padding: 3px 0; }
.original-caption p { max-height: 240px; overflow: auto; white-space: pre-wrap; overflow-wrap: anywhere; line-height: 1.75; margin: 8px 0 0; padding: 12px; background: #f7f8fa; border-radius: 6px; color: #555b66; }
.actions .el-button + .el-button {
  margin-left: 0;
}
.skills {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  align-items: center;
}
.clickable {
  cursor: pointer;
}
.report-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  align-items: center;
  margin-bottom: 12px;
}
.gallery-nav {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
  margin-top: 10px;
}
.preview-tip { color: #909399; font-size: 12px; margin: 8px 0; text-align: center; }
.music { margin-top: 16px; padding: 12px; border-radius: 8px; background: #f5f7fa; font-size: 13px; }
.music audio { display: block; width: 100%; margin-top: 8px; }
.transcript-source { margin: 12px 0; }
.transcript-source pre { white-space: pre-wrap; overflow-wrap: anywhere; font: inherit; }
@media (max-width: 900px) {
  .top {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
