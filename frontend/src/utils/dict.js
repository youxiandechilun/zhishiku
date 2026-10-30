// 状态与枚举的中文名称、标签颜色

export const fetchStatus = {
  pending: { label: '待拉取', type: 'info' },
  fetching: { label: '拉取中', type: 'warning' },
  done: { label: '已完成', type: 'success' },
  failed: { label: '拉取失败', type: 'danger' }
}

export const analysisStatus = {
  none: { label: '未分析', type: 'info' },
  queued: { label: '排队中', type: 'warning' },
  running: { label: '分析中', type: 'primary' },
  done: { label: '已分析', type: 'success' },
  failed: { label: '分析失败', type: 'danger' }
}

export const taskStatus = {
  pending: { label: '排队中', type: 'warning' },
  running: { label: '运行中', type: 'primary' },
  success: { label: '成功', type: 'success' },
  failed: { label: '失败', type: 'danger' },
  canceled: { label: '已取消', type: 'info' }
}

export const taskType = {
  fetch_creator: { label: '拉取博主', type: 'info' },
  analyze_video: { label: '视频分析', type: 'primary' },
  distill_skill: { label: '提炼技能', type: 'success' },
  distill_auto: { label: '自动提炼', type: 'warning' },
  compose_skill: { label: '综合蒸馏', type: 'success' }
}

export const skillScope = {
  focused: { label: '专题 Skill', type: 'info' },
  creator: { label: '博主 Skill', type: 'primary' },
  track: { label: '赛道 Skill', type: 'success' },
  fusion: { label: '融合 Skill', type: 'warning' }
}

export const protocols = {
  chat: { label: 'OpenAI 对话接口', type: 'primary' },
  qwen_omni: { label: 'Qwen Omni 音频接口', type: 'info' },
  responses: { label: 'OpenAI Responses 接口', type: 'success' },
  anthropic: { label: 'Anthropic 接口', type: 'warning' }
}

export const accountStatus = {
  valid: { label: '登录有效', type: 'success' },
  invalid: { label: '已失效', type: 'danger' }
}

/** 字典转下拉选项 */
export function options(dict) {
  return Object.entries(dict).map(([value, v]) => ({ value, label: v.label }))
}

/** 常见供应商模板：选择后自动填好地址与协议，用户只需粘贴密钥 */
export const providerPresets = [
  { name: 'OpenAI', protocol: 'responses', baseUrl: 'https://api.openai.com/v1' },
  { name: 'Anthropic', protocol: 'anthropic', baseUrl: 'https://api.anthropic.com' },
  { name: 'Google Gemini', protocol: 'chat', baseUrl: 'https://generativelanguage.googleapis.com/v1beta/openai' },
  { name: '阿里云百炼', protocol: 'chat', baseUrl: 'https://dashscope.aliyuncs.com/compatible-mode/v1' },
  { name: '火山方舟（豆包）', protocol: 'chat', baseUrl: 'https://ark.cn-beijing.volces.com/api/v3' },
  { name: 'DeepSeek', protocol: 'chat', baseUrl: 'https://api.deepseek.com/v1' },
  { name: '硅基流动', protocol: 'chat', baseUrl: 'https://api.siliconflow.cn/v1' },
  { name: '智谱', protocol: 'chat', baseUrl: 'https://open.bigmodel.cn/api/paas/v4' },
  { name: 'OpenRouter', protocol: 'chat', baseUrl: 'https://openrouter.ai/api/v1' },
  { name: '自定义 / 中转站', protocol: 'chat', baseUrl: '' }
]

export const contextOptions = [32000, 64000, 128000, 200000, 256000, 400000, 1000000, 2000000]
export const outputOptions = [4096, 8192, 16000, 32000, 64000, 128000]

export function tokenLabel(n) {
  if (!n) return '-'
  return n >= 1000000 ? `${n / 1000000}M` : `${Math.round(n / 1000)}K`
}

/** 1.2万 / 3.4亿 */
export function formatCount(n) {
  if (n === null || n === undefined) return '-'
  if (n >= 100000000) return (n / 100000000).toFixed(1) + '亿'
  if (n >= 10000) return (n / 10000).toFixed(1) + '万'
  return String(n)
}

export function formatDuration(sec) {
  if (!sec) return '-'
  const s = Math.round(sec)
  return `${Math.floor(s / 60)}:${String(s % 60).padStart(2, '0')}`
}

export function costTime(start, end) {
  if (!start) return '-'
  const ms = (end ? new Date(end) : new Date()) - new Date(start)
  const s = Math.max(0, Math.round(ms / 1000))
  return s >= 60 ? `${Math.floor(s / 60)}分${s % 60}秒` : `${s}秒`
}

export function parseTags(json) {
  try {
    const v = JSON.parse(json || '[]')
    return Array.isArray(v) ? v : []
  } catch {
    return []
  }
}
