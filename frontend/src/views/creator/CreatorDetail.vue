<template>
  <div v-loading="!creator" class="page">
    <template v-if="creator">
      <div class="panel header">
        <el-button icon="ArrowLeft" text @click="router.push('/creators')">返回</el-button>
        <el-avatar :size="72" :src="mediaUrl(creator.avatar)">{{ creator.nickname?.slice(0, 1) }}</el-avatar>
        <div class="info">
          <div class="name">
            {{ creator.nickname }}
            <el-tag v-if="creator.trackName" :color="creator.trackColor" effect="dark" size="small" style="border: none">
              {{ creator.trackName }}
            </el-tag>
            <el-tag v-else type="info" size="small">未分类</el-tag>
            <DictTag v-if="creator.fetchStatus !== 'done'" :dict="fetchStatus" :value="creator.fetchStatus" />
          </div>
          <div class="muted">
            抖音号：{{ creator.uniqueId || '-' }} ｜ IP 属地：{{ creator.ipLocation || '-' }} ｜
            最近拉取：{{ creator.lastFetchTime || '-' }}
          </div>
          <div class="signature">{{ creator.signature || '暂无简介' }}</div>
          <div v-if="creator.remark" class="muted">备注：{{ creator.remark }}</div>
        </div>
        <div class="stats">
          <el-statistic title="粉丝" :value="creator.followerCount" />
          <el-statistic title="获赞" :value="creator.totalFavorited" />
          <el-statistic title="作品" :value="creator.awemeCount" />
          <el-statistic title="已拉取" :value="creator.videoCount" />
          <el-statistic title="已分析" :value="creator.analyzedCount" />
          <el-statistic title="技能" :value="creator.skillCount" />
        </div>
        <div class="ops">
          <el-button type="primary" icon="MagicStick" @click="composeDialog.open({ creatorId: creator.id })">一键蒸馏博主 Skill</el-button>
          <el-button icon="Edit" @click="formDialog.open(creator)">编辑</el-button>
          <el-button icon="RefreshRight" :disabled="['pending', 'fetching'].includes(creator.fetchStatus)" @click="refresh">
            重新拉取
          </el-button>
          <el-button icon="Link" @click="openHomepage">抖音主页</el-button>
        </div>
      </div>

      <div class="panel">
        <el-tabs v-model="tab">
          <el-tab-pane :label="`视频（${creator.videoCount}）`" name="videos">
            <VideoTable :creator-id="creator.id" :creator-name="creator.nickname" @changed="loadCreator" />
          </el-tab-pane>
          <el-tab-pane :label="`技能（${creator.skillCount}）`" name="skills" lazy>
            <el-table :data="skills" border>
              <el-table-column type="index" label="序号" width="60" align="center" />
              <el-table-column label="技能名称" min-width="200">
                <template #default="{ row }">
                  <el-link type="primary" @click="router.push(`/skills/${row.id}`)">{{ row.name }}</el-link>
                </template>
              </el-table-column>
              <el-table-column prop="description" label="简介" min-width="260" show-overflow-tooltip />
              <el-table-column label="标签" min-width="160">
                <template #default="{ row }">
                  <el-tag v-for="t in parseTags(row.tags)" :key="t" size="small" effect="plain" style="margin: 2px">{{ t }}</el-tag>
                </template>
              </el-table-column>
              <el-table-column prop="videoCount" label="来源视频" width="90" align="center" />
              <el-table-column prop="createTime" label="创建时间" width="170" align="center" />
              <el-table-column label="操作" width="100" align="center">
                <template #default="{ row }">
                  <el-button link type="primary" icon="View" @click="router.push(`/skills/${row.id}`)">查看</el-button>
                </template>
              </el-table-column>
            </el-table>
          </el-tab-pane>
        </el-tabs>
      </div>
    </template>
    <CreatorFormDialog ref="formDialog" @saved="loadCreator" />
    <SkillComposeDialog ref="composeDialog" />
  </div>
</template>

<script setup>
import { onMounted, onUnmounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { creatorApi, skillApi } from '@/api'
import { mediaUrl } from '@/utils/request'
import { fetchStatus, parseTags } from '@/utils/dict'
import DictTag from '@/components/DictTag.vue'
import VideoTable from '@/components/VideoTable.vue'
import CreatorFormDialog from './CreatorFormDialog.vue'
import SkillComposeDialog from '@/components/SkillComposeDialog.vue'

const route = useRoute()
const router = useRouter()
const id = Number(route.params.id)
const creator = ref(null)
const skills = ref([])
const tab = ref('videos')
const formDialog = ref()
const composeDialog = ref()

async function loadCreator() {
  creator.value = await creatorApi.detail(id)
}

async function loadSkills() {
  skills.value = (await skillApi.page({ creatorId: id, pageNum: 1, pageSize: 200 })).rows
}

watch(tab, (v) => v === 'skills' && loadSkills())

async function refresh() {
  await creatorApi.refresh([id])
  ElMessage.success('已加入任务队列')
  loadCreator()
}

function openHomepage() {
  window.open(creator.value.homepageUrl, '_blank')
}

// 拉取中自动刷新
let timer
onMounted(() => {
  loadCreator()
  timer = setInterval(() => {
    if (creator.value && ['pending', 'fetching'].includes(creator.value.fetchStatus)) loadCreator()
  }, 4000)
})
onUnmounted(() => clearInterval(timer))
</script>

<style scoped>
.header {
  display: flex;
  align-items: flex-start;
  gap: 16px;
  padding-bottom: 16px;
  flex-wrap: wrap;
}
.info {
  flex: 1;
  min-width: 260px;
}
.name {
  font-size: 20px;
  font-weight: 600;
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 6px;
}
.signature {
  margin-top: 8px;
  font-size: 13px;
  white-space: pre-line;
  color: var(--el-text-color-regular);
}
.stats {
  display: grid;
  grid-template-columns: repeat(6, 90px);
  gap: 8px;
  text-align: center;
}
.ops {
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.ops .el-button + .el-button {
  margin-left: 0;
}
</style>
