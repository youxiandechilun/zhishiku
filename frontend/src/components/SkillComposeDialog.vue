<template>
  <el-dialog v-model="visible" title="蒸馏 Skill" width="920px" align-center append-to-body destroy-on-close class="compose-dialog">
    <el-form label-position="top" class="compose-form" @submit.prevent>
      <el-form-item label="生成类型">
        <el-radio-group v-model="form.scope" @change="scopeChanged">
          <el-radio-button value="creator">博主 Skill</el-radio-button>
          <el-radio-button value="track">赛道 Skill</el-radio-button>
          <el-radio-button value="fusion">自由融合 Skill</el-radio-button>
        </el-radio-group>
        <div class="form-tip">视频和已有 Skill 都能作为材料；产物可以继续勾选，再次蒸馏。</div>
      </el-form-item>
      <div class="form-grid">
        <el-form-item v-if="form.scope === 'creator'" label="归属博主" required>
          <el-select v-model="form.creatorId" filterable placeholder="选择博主" @change="ownerChanged">
            <el-option v-for="c in creators" :key="c.id" :label="c.nickname" :value="c.id" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="form.scope === 'track'" label="归属赛道" required>
          <el-select v-model="form.trackId" placeholder="选择赛道" @change="ownerChanged">
            <el-option v-for="t in tracks" :key="t.id" :label="t.name" :value="t.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="Skill 名称（可选）">
          <el-input v-model="form.name" placeholder="留空则按材料生成名称" maxlength="128" />
        </el-form-item>
      </div>
      <el-form-item v-if="form.scope === 'creator'" label="视频范围">
        <el-radio-group v-model="form.videoScope">
          <el-radio value="latest">最近发布的视频</el-radio>
          <el-radio value="analyzed">最近已分析的视频</el-radio>
          <el-radio value="selected">自行选择视频</el-radio>
        </el-radio-group>
        <div v-if="form.videoScope !== 'selected'" class="range-options">
          <span>选取</span><el-input-number v-model="form.count" :min="1" :max="200" :step="10" /><span>条</span>
          <el-checkbox v-if="form.videoScope === 'latest'" v-model="form.refreshLatest">先更新博主最新作品</el-checkbox>
        </div>
      </el-form-item>
      <el-form-item v-if="form.scope !== 'creator' || form.videoScope === 'selected'" label="视频材料（可选，可搜索后多选）">
        <el-select v-model="form.videoIds" multiple filterable remote :remote-method="searchVideos" :loading="videoLoading"
          collapse-tags :max-collapse-tags="3" collapse-tags-tooltip placeholder="搜索标题，可与 Skill 材料一起蒸馏">
          <el-option v-for="v in videoOptions" :key="v.id" :value="v.id" :label="videoTitle(v)" />
        </el-select>
        <el-button v-if="videoPage * 50 < videoTotal" link type="primary" :loading="videoLoading" @click="searchVideos(videoKeyword, true)">加载更多视频（共 {{ videoTotal }} 条）</el-button>
      </el-form-item>
      <el-form-item label="Skill 材料（可多选，可混合不同层级）">
        <el-checkbox v-if="form.scope === 'track'" v-model="form.includeTrackSkills">使用当前赛道的全部 Skill</el-checkbox>
        <el-select v-model="form.skillIds" multiple filterable remote :remote-method="searchSkills" :loading="skillLoading"
          collapse-tags :max-collapse-tags="4" collapse-tags-tooltip placeholder="搜索已有 Skill；支持博主、赛道、融合 Skill 再蒸馏">
          <el-option v-for="s in skillOptions" :key="s.id" :value="s.id"
            :label="`${s.name} · ${scopeLabels[s.scope] || '专题'}${s.creatorNickname ? ' · ' + s.creatorNickname : s.trackName ? ' · ' + s.trackName : ''}`" />
        </el-select>
        <el-button v-if="skillPage * 100 < skillTotal" link type="primary" :loading="skillLoading" @click="searchSkills(skillKeyword, true)">加载更多 Skill（共 {{ skillTotal }} 份）</el-button>
        <div class="form-tip">博主 Skill 使用本博主材料，赛道 Skill 使用同赛道材料；跨博主、跨赛道任意组合可选「自由融合」。</div>
      </el-form-item>
      <el-form-item label="蒸馏方向（可多选，也可输入新方向）">
        <el-select v-model="form.directions" multiple filterable allow-create default-first-option clearable
          placeholder="留空也会按完整维度归纳">
          <el-option v-for="d in presets" :key="d" :label="d" :value="d" />
        </el-select>
        <div class="form-tip">默认覆盖全部常用方向，材料不足的部分会注明证据不足。</div>
      </el-form-item>
      <el-form-item label="本次补充要求">
        <el-input v-model="form.requirement" type="textarea" :rows="2" maxlength="4000" show-word-limit
          placeholder="例如：对比不同博主的共性和差异，输出可复用模板；融合剧情叙事与知识口播的方法。" />
      </el-form-item>
      <div class="processing-options">
        <el-checkbox v-model="form.autoAnalyze">自动分析缺少报告的视频</el-checkbox>
        <el-checkbox v-model="form.allowPartial">允许部分材料失败时继续，并标明缺失</el-checkbox>
        <el-checkbox v-if="preview?.longVideoCount" v-model="form.allowLongVideos">包含长视频，按完整时长处理</el-checkbox>
      </div>
      <div v-loading="previewLoading" class="material-preview">
        <div class="preview-title">本次材料预览</div>
        <el-alert v-if="previewError" :title="previewError" type="warning" :closable="false" />
        <template v-else-if="preview">
          <div class="preview-stats">
            <span>视频 <b>{{ preview.videoCount }}</b> 条</span>
            <span>已有报告 <b>{{ preview.analyzedCount }}</b> 条</span>
            <span>需分析 <b>{{ preview.needsAnalysis }}</b> 条</span>
            <span>来源 Skill <b>{{ preview.skillCount }}</b> 份</span>
          </div>
          <div v-for="note in preview.notes" :key="note" class="form-tip">{{ note }}</div>
          <el-collapse v-if="preview.videos.length || preview.skills.length" class="source-list">
            <el-collapse-item title="查看本次选取的视频和 Skill">
              <div v-for="v in preview.videos" :key="`v${v.id}`" class="source-row">
                <span>V{{ v.id }} · {{ videoTitle(v) }}</span>
                <span class="muted">{{ v.publishTime?.slice(0, 10) }} · {{ v.analysisStatus === 'done' ? '已分析' : '需分析' }}</span>
              </div>
              <div v-for="s in preview.skills" :key="`s${s.id}`" class="source-row">
                <span>S{{ s.id }} · {{ s.name }}</span><span class="muted">{{ s.creatorNickname || s.trackName || '自由融合' }}</span>
              </div>
            </el-collapse-item>
          </el-collapse>
        </template>
      </div>
      <div class="form-tip">自动分析和蒸馏会调用当前启用的模型。已有报告会复用，材料较多时会分批归纳，完成后自动保存到知识库。</div>
    </el-form>
    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :disabled="!canSubmit" :loading="saving" @click="submit">开始蒸馏</el-button>
    </template>
  </el-dialog>
</template>

<script setup>
import { computed, onBeforeUnmount, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { skillApi, videoApi } from '@/api'
import { useCreatorOptions, useTrackOptions } from '@/utils/options'
import { videoTitle } from '@/utils/videoTitles'
const presets = ['选题策略与定位', '开头钩子与吸引力', '内容结构与叙事节奏', '口播表达与人设风格', '拍摄机位与画面设计', '剪辑节奏与字幕包装', '评论互动与涨粉引导', '转化方法与适用边界']
const scopeLabels = { focused: '专题', creator: '博主', track: '赛道', fusion: '融合' }
const defaults = () => ({ scope: 'creator', creatorId: undefined, trackId: undefined, videoScope: 'latest', count: 30,
  refreshLatest: true, autoAnalyze: true, allowPartial: false, allowLongVideos: true, includeTrackSkills: false,
  videoIds: [], skillIds: [], directions: [...presets], name: '', requirement: '' })
const emit = defineEmits(['submitted'])
const router = useRouter()
const { creators, loadCreators } = useCreatorOptions()
const { tracks, loadTracks } = useTrackOptions()
const visible = ref(false)
const saving = ref(false)
const previewLoading = ref(false)
const preview = ref(null)
const previewError = ref('')
const form = reactive(defaults())
const videoOptions = ref([])
const skillOptions = ref([])
const videoLoading = ref(false)
const skillLoading = ref(false)
const videoPage = ref(1), videoTotal = ref(0), videoKeyword = ref('')
const skillPage = ref(1), skillTotal = ref(0), skillKeyword = ref('')
let timer, revision = 0, videoSearchRevision = 0, skillSearchRevision = 0
const canSubmit = computed(() => !previewLoading.value && !previewError.value && preview.value &&
  (preview.value.videoCount + preview.value.skillCount > 0 || (form.scope === 'creator' && form.videoScope === 'latest' && form.refreshLatest)))

function requestData() {
  return { ...form, creatorId: form.scope === 'creator' ? form.creatorId : undefined, trackId: form.scope === 'track' ? form.trackId : undefined,
    videoScope: form.scope === 'creator' ? form.videoScope : 'selected', directions: [...form.directions], videoIds: [...form.videoIds], skillIds: [...form.skillIds] }
}
function mergeOptions(oldRows, newRows, selected) {
  return [...new Map([...oldRows.filter(r => selected.includes(r.id)), ...newRows].map(r => [r.id, r])).values()]
}
async function searchVideos(keyword = '', more = false) {
  if (more && videoLoading.value) return
  const current = ++videoSearchRevision
  const pageNum = more ? videoPage.value + 1 : 1
  videoKeyword.value = keyword
  videoLoading.value = true
  try {
    const data = await videoApi.page({ keyword, pageNum, pageSize: 50, orderBy: 'publish', creatorId: form.scope === 'creator' ? form.creatorId : undefined,
      trackId: form.scope === 'track' ? form.trackId : undefined })
    if (current === videoSearchRevision) {
      videoOptions.value = mergeOptions(videoOptions.value, more ? [...videoOptions.value, ...data.rows] : data.rows, form.videoIds)
      videoPage.value = pageNum; videoTotal.value = data.total
    }
  } finally { if (current === videoSearchRevision) videoLoading.value = false }
}
async function searchSkills(keyword = '', more = false) {
  if (more && skillLoading.value) return
  const current = ++skillSearchRevision
  const pageNum = more ? skillPage.value + 1 : 1
  skillKeyword.value = keyword
  skillLoading.value = true
  try {
    const data = await skillApi.page({ keyword, pageNum, pageSize: 100, creatorId: form.scope === 'creator' ? form.creatorId : undefined,
      trackId: form.scope === 'track' ? form.trackId : undefined })
    if (current === skillSearchRevision) {
      skillOptions.value = mergeOptions(skillOptions.value, more ? [...skillOptions.value, ...data.rows] : data.rows, form.skillIds)
      skillPage.value = pageNum; skillTotal.value = data.total
    }
  } finally { if (current === skillSearchRevision) skillLoading.value = false }
}
function scopeChanged() {
  if (form.scope !== 'creator') form.videoScope = 'selected'
  if (form.scope === 'track' && !form.skillIds.length) form.includeTrackSkills = true
  if (form.scope !== 'track') form.includeTrackSkills = false
  searchSkills(); searchVideos()
}
function ownerChanged() { searchSkills(); searchVideos() }
async function updatePreview(version = ++revision) {
  if (!visible.value) return
  if ((form.scope === 'creator' && !form.creatorId) || (form.scope === 'track' && !form.trackId)) {
    preview.value = null; previewError.value = form.scope === 'creator' ? '请选择博主' : '请选择赛道'; previewLoading.value = false; return
  }
  previewLoading.value = true
  try {
    const data = await skillApi.composePreview(requestData())
    if (version !== revision || !visible.value) return
    preview.value = data; previewError.value = ''
    videoOptions.value = mergeOptions(videoOptions.value, data.videos, form.videoIds)
    skillOptions.value = mergeOptions(skillOptions.value, data.skills, form.skillIds)
  } catch (error) {
    if (version === revision) { preview.value = null; previewError.value = error.message || '材料预览失败' }
  } finally { if (version === revision) previewLoading.value = false }
}
watch(form, () => {
  if (!visible.value) return
  clearTimeout(timer)
  const version = ++revision
  previewLoading.value = true
  timer = setTimeout(() => updatePreview(version), 300)
}, { deep: true })
watch(visible, value => { if (!value) { clearTimeout(timer); revision++; previewLoading.value = false } })
async function open(options = {}) {
  clearTimeout(timer); revision++
  Object.assign(form, defaults(), options)
  if (form.videoIds.length) { form.videoScope = 'selected'; form.refreshLatest = false }
  if (form.scope !== 'creator') form.videoScope = 'selected'
  if (form.scope === 'track' && !form.skillIds.length) form.includeTrackSkills = true
  preview.value = null; previewError.value = ''; videoOptions.value = []; skillOptions.value = []
  visible.value = true
  await Promise.all([loadCreators(), loadTracks()])
  searchVideos(); searchSkills()
  clearTimeout(timer)
  await updatePreview()
}
async function submit() {
  if (saving.value || !canSubmit.value) return
  saving.value = true
  try {
    const taskId = await skillApi.compose(requestData())
    visible.value = false
    emit('submitted', taskId)
    ElMessage.success('已提交蒸馏任务，补齐分析后会自动生成 Skill')
    router.push('/tasks')
  } finally { saving.value = false }
}
onBeforeUnmount(() => { clearTimeout(timer); revision++ })
defineExpose({ open })
</script>

<style scoped>
.compose-form { padding: 0 8px 12px 0; }
.compose-form .el-select { width: 100%; }
.compose-form .form-tip { flex-basis: 100%; }
.form-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 16px; }
.range-options, .processing-options { display: flex; flex-wrap: wrap; gap: 8px 16px; align-items: center; width: 100%; margin-top: 8px; }
.processing-options { margin-bottom: 14px; }
.material-preview { min-height: 72px; border: 1px solid #e4e7ed; background: #fafbfc; padding: 14px; border-radius: 8px; margin-bottom: 12px; }
.preview-title { font-weight: 600; margin-bottom: 10px; }
.preview-stats { display: grid; grid-template-columns: repeat(4,minmax(0,1fr)); gap: 10px; font-size: 13px; }
.preview-stats b { color: #409eff; }
.source-list { margin-top: 8px; }
.source-row { display: flex; justify-content: space-between; gap: 12px; padding: 6px 0; overflow-wrap: anywhere; }
.source-row .muted { flex-shrink: 0; }
@media(max-width: 640px) { .form-grid { grid-template-columns: minmax(0,1fr); gap: 0; } .preview-stats { grid-template-columns: repeat(2,minmax(0,1fr)); } .source-row { flex-direction: column; gap: 2px; } }
</style>
