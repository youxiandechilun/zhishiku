<template>
  <div v-loading="!skill" class="page">
    <template v-if="skill">
      <div class="panel header">
        <el-button icon="ArrowLeft" text @click="router.back()">返回</el-button>
        <div class="info">
          <div class="name">{{ skill.name }}</div>
          <div class="desc">{{ skill.description }}</div>
          <div class="meta">
            <DictTag :dict="skillScope" :value="skill.scope || 'focused'" />
            <el-avatar v-if="skill.creatorId" :size="22" :src="mediaUrl(skill.creatorAvatar)">{{ skill.creatorNickname?.slice(0, 1) }}</el-avatar>
            <el-link v-if="skill.creatorId" type="primary" @click="router.push(`/creators/${skill.creatorId}`)">{{ skill.creatorNickname }}</el-link>
            <el-tag v-if="skill.trackName" :color="skill.trackColor" effect="dark" size="small" style="border: none">
              {{ skill.trackName }}
            </el-tag>
            <el-tag v-for="t in parseTags(skill.tags)" :key="t" size="small" effect="plain">{{ t }}</el-tag>
            <span class="muted">｜ {{ skill.modelName }} ｜ 更新于 {{ skill.updateTime }}</span>
          </div>
        </div>
        <div class="ops">
          <el-button type="primary" icon="Connection" @click="composeDialog.open({ scope: 'fusion', skillIds: [skill.id], videoScope: 'selected' })">继续蒸馏</el-button>
          <el-button type="success" icon="MagicStick" @click="createDialog.open(skill)">用它创作</el-button>
          <el-button icon="Edit" @click="openEdit">编辑</el-button>
          <el-button icon="Download" @click="download">导出</el-button>
          <el-button type="danger" plain icon="Delete" @click="remove">删除</el-button>
        </div>
      </div>

      <div v-if="coverage || parseTags(skill.directions).length" class="panel coverage">
        <div v-if="coverage" class="coverage-summary">
          本次采用 {{ coverage.usedVideoCount }} / {{ coverage.plannedVideoCount }} 条直接视频材料、{{ coverage.sourceSkillCount }} 份 Skill；
          关联去重后的原始视频 {{ coverage.linkedVideoCount }} 条。
        </div>
        <div class="direction-tags"><el-tag v-for="direction in parseTags(skill.directions)" :key="direction" effect="plain">{{ direction }}</el-tag></div>
        <el-alert v-if="coverage?.missing?.length" :title="`本次有 ${coverage.missing.length} 条视频材料未采用，报告已标明覆盖限制。`" type="warning" :closable="false" />
      </div>
      <div class="body">
        <div class="panel content">
          <MarkdownView :content="skill.content" />
        </div>
        <div class="panel side">
          <template v-if="sourceSkills.length">
            <div class="side-title">来源 Skill（{{ sourceSkills.length }}）</div>
            <div v-for="s in sourceSkills" :key="s.id" class="skill-source">
              <el-link v-if="s.available" type="primary" @click="router.push(`/skills/${s.id}`)">S{{ s.id }} · {{ s.name }}</el-link>
              <span v-else>{{ s.name }}（上游已删除，快照保留）</span>
              <div class="muted">{{ skillScope[s.scope]?.label || '专题 Skill' }} · {{ s.creatorNickname || s.trackName || '自由融合' }}</div>
            </div>
          </template>
          <div class="side-title">来源视频（{{ videos.length }}）</div>
          <div v-for="v in videos" :key="v.id" class="video-item" @click="drawer.open(v.id)">
            <el-image :src="mediaUrl(v.cover)" fit="cover" class="thumb" />
            <div class="v-info">
              <div class="ellipsis-2">{{ videoTitle(v) }}</div>
              <div class="muted">点赞 {{ formatCount(v.diggCount) }} ｜ {{ v.publishTime?.slice(0, 10) }}</div>
            </div>
          </div>
          <el-empty v-if="!videos.length" description="无" :image-size="60" />
        </div>
      </div>
    </template>

    <el-dialog v-model="edit.visible" title="编辑技能" width="900px" align-center append-to-body destroy-on-close>
      <el-form ref="editRef" :model="edit.form" :rules="rules" label-width="80px">
        <el-form-item label="名称" prop="name">
          <el-input v-model="edit.form.name" maxlength="128" show-word-limit />
        </el-form-item>
        <el-form-item label="简介">
          <el-input v-model="edit.form.description" type="textarea" :rows="2" maxlength="2000000" />
        </el-form-item>
        <el-form-item label="标签">
          <el-select v-model="edit.form.tags" multiple filterable allow-create default-first-option placeholder="输入后回车添加" style="width: 100%" />
        </el-form-item>
        <el-form-item label="正文" prop="content">
          <el-input v-model="edit.form.content" type="textarea" :rows="22" class="mono" />
          <div class="form-tip">正文为 Markdown 格式：# 表示标题，- 表示列表，| 表示表格</div>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="edit.visible = false">取消</el-button>
        <el-button type="primary" :loading="edit.saving" @click="saveEdit">保存</el-button>
      </template>
    </el-dialog>

    <CreateDialog ref="createDialog" />
    <VideoDrawer ref="drawer" />
    <SkillComposeDialog ref="composeDialog" />
  </div>
</template>

<script setup>
import { computed, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { skillApi } from '@/api'
import { mediaUrl } from '@/utils/request'
import { videoTitle } from '@/utils/videoTitles'
import { formatCount, parseTags, skillScope } from '@/utils/dict'
import { confirm } from '@/utils/useTable'
import MarkdownView from '@/components/MarkdownView.vue'
import CreateDialog from '@/components/CreateDialog.vue'
import VideoDrawer from '@/components/VideoDrawer.vue'
import SkillComposeDialog from '@/components/SkillComposeDialog.vue'
import DictTag from '@/components/DictTag.vue'

const route = useRoute()
const router = useRouter()
const skill = ref(null)
const videos = ref([])
const sourceSkills = ref([])
const composeDialog = ref()
const coverage = computed(() => { try { return JSON.parse(skill.value?.sourceSnapshot || 'null') } catch { return null } })
const createDialog = ref()
const drawer = ref()
const editRef = ref()
const edit = reactive({ visible: false, saving: false, form: {} })
const rules = {
  name: [{ required: true, message: '请填写名称', trigger: 'blur' }],
  content: [{ required: true, message: '正文不能为空', trigger: 'blur' }]
}

async function load() {
  const id = Number(route.params.id)
  skill.value = null
  const d = await skillApi.detail(id)
  if (Number(route.params.id) !== id) return
  skill.value = d.skill
  videos.value = d.videos
  sourceSkills.value = d.sourceSkills || []
}

function openEdit() {
  const s = skill.value
  edit.form = { id: s.id, name: s.name, description: s.description, tags: parseTags(s.tags), content: s.content }
  edit.visible = true
}

async function saveEdit() {
  await editRef.value.validate()
  edit.saving = true
  try {
    await skillApi.update(edit.form)
    ElMessage.success('保存成功')
    edit.visible = false
    load()
  } finally {
    edit.saving = false
  }
}

function download() {
  window.open(skillApi.exportUrl(skill.value.id), '_blank')
}

async function remove() {
  if (!(await confirm(`确定删除技能「${skill.value.name}」吗？相关创作记录也会删除。`, '删除确认', '删除'))) return
  await skillApi.remove([skill.value.id])
  ElMessage.success('已删除')
  router.replace('/skills')
}

watch(() => route.params.id, load, { immediate: true })
</script>

<style scoped>
.header {
  display: flex;
  gap: 12px;
  align-items: flex-start;
  padding-bottom: 16px;
}
.info {
  flex: 1;
  min-width: 0;
}
.name {
  font-size: 20px;
  font-weight: 600;
}
.desc {
  margin: 6px 0 10px;
  color: var(--el-text-color-regular);
}
.meta {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
}
.ops {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}
.body {
  display: flex;
  gap: 12px;
  align-items: flex-start;
}
.content {
  flex: 1;
  min-width: 0;
  padding: 20px 28px;
}
.side {
  width: 300px;
  flex-shrink: 0;
  padding-bottom: 12px;
  position: sticky;
  top: 0;
}
.side-title {
  font-weight: 600;
  margin-bottom: 10px;
}
.video-item {
  display: flex;
  gap: 10px;
  padding: 8px;
  border-radius: 6px;
  cursor: pointer;
  font-size: 13px;
}
.video-item:hover {
  background: var(--el-fill-color-light);
}
.thumb {
  width: 54px;
  height: 72px;
  border-radius: 4px;
  flex-shrink: 0;
  background: var(--el-fill-color);
}
.v-info {
  display: flex;
  flex-direction: column;
  justify-content: space-between;
}
.mono :deep(textarea) {
  font-family: Consolas, 'Courier New', monospace;
  font-size: 13px;
}
.coverage-summary { margin-bottom: 10px; color: #606266; }
.direction-tags { display: flex; flex-wrap: wrap; gap: 8px; }
.skill-source { padding: 9px 0; border-bottom: 1px solid #ebeef5; margin-bottom: 8px; overflow-wrap: anywhere; }
@media(max-width: 1000px) { .header, .body { flex-direction: column; } .side { width: 100%; position: static; box-sizing: border-box; } .content { width: 100%; box-sizing: border-box; padding: 16px; } }
</style>
