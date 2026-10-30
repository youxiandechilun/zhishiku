<template>
  <el-dialog v-model="visible" title="用技能创作" width="860px" align-center append-to-body destroy-on-close :close-on-click-modal="false">
    <el-form v-if="!result" ref="formRef" :model="form" :rules="rules" label-width="90px">
      <el-form-item label="使用技能">
        <b>{{ skillName }}</b>
      </el-form-item>
      <el-form-item label="选题" prop="topic">
        <el-input v-model="form.topic" placeholder="例如：普通人如何靠副业多赚一份工资" maxlength="500" show-word-limit />
      </el-form-item>
      <el-form-item label="期望时长">
        <el-radio-group v-model="form.duration">
          <el-radio-button v-for="d in durations" :key="d.value" :value="d.value">{{ d.label }}</el-radio-button>
        </el-radio-group>
      </el-form-item>
      <el-form-item label="补充要求">
        <el-input
          v-model="form.requirement"
          type="textarea"
          :rows="4"
          maxlength="2000"
          show-word-limit
          placeholder="可选。例如：我是宝妈，只能在家里拍；需要植入一款学习机；语气轻松一点"
        />
      </el-form-item>
      <el-alert type="info" :closable="false" show-icon>
        生成内容包括：标题备选、开头钩子、完整口播文案、分镜拍摄表、拍摄准备和剪辑建议，通常需要 30 秒到 2 分钟。
      </el-alert>
    </el-form>

    <div v-else class="result">
      <MarkdownView :content="result.content" />
    </div>

    <template #footer>
      <template v-if="!result">
        <el-button @click="visible = false">取消</el-button>
        <el-button type="primary" icon="MagicStick" :loading="loading" @click="generate">
          {{ loading ? '正在生成，请稍候…' : '开始生成' }}
        </el-button>
      </template>
      <template v-else>
        <span class="muted" style="margin-right: 12px">已自动保存到「创作记录」</span>
        <el-button icon="CopyDocument" @click="copy">复制全文</el-button>
        <el-button @click="result = null">换个选题</el-button>
        <el-button type="primary" @click="visible = false">完成</el-button>
      </template>
    </template>
  </el-dialog>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { skillApi } from '@/api'
import MarkdownView from './MarkdownView.vue'

const durations = [
  { label: '15 秒', value: 15 },
  { label: '30 秒', value: 30 },
  { label: '1 分钟', value: 60 },
  { label: '2 分钟', value: 120 },
  { label: '3 分钟以上', value: 200 }
]
const visible = ref(false)
const loading = ref(false)
const skillId = ref()
const skillName = ref('')
const result = ref(null)
const formRef = ref()
const form = reactive({ topic: '', duration: 60, requirement: '' })
const rules = { topic: [{ required: true, message: '请填写选题', trigger: 'blur' }] }

function open(skill) {
  skillId.value = skill.id
  skillName.value = skill.name
  result.value = null
  Object.assign(form, { topic: '', duration: 60, requirement: '' })
  visible.value = true
}

async function generate() {
  await formRef.value.validate()
  loading.value = true
  try {
    result.value = await skillApi.create({ skillId: skillId.value, ...form })
  } finally {
    loading.value = false
  }
}

async function copy() {
  await navigator.clipboard.writeText(result.value.content)
  ElMessage.success('已复制')
}

defineExpose({ open })
</script>

<style scoped>
.result {
  max-height: 68vh;
  overflow-y: auto;
  padding-right: 8px;
}
</style>
