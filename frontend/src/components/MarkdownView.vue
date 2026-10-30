<template>
  <div class="markdown-body" v-html="html" />
</template>

<script setup>
import { computed } from 'vue'
import MarkdownIt from 'markdown-it'

const md = new MarkdownIt({ html: false, linkify: true, breaks: true })
const props = defineProps({ content: { type: String, default: '' } })

const html = computed(() =>
  md
    .render(props.content || '')
    // 渲染 Markdown 任务清单
    .replace(/<li>\[ \]/g, '<li class="task">☐')
    .replace(/<li>\[x\]/gi, '<li class="task">☑')
)
</script>

<style>
.markdown-body {
  font-size: 14px;
  line-height: 1.75;
  color: var(--el-text-color-primary);
  word-break: break-word;
}
.markdown-body h1 {
  font-size: 22px;
  margin: 8px 0 16px;
  padding-bottom: 8px;
  border-bottom: 1px solid var(--el-border-color-lighter);
}
.markdown-body h2 {
  font-size: 18px;
  margin: 24px 0 12px;
  padding-left: 10px;
  border-left: 4px solid var(--el-color-primary);
}
.markdown-body h3 {
  font-size: 15px;
  margin: 18px 0 8px;
}
.markdown-body p {
  margin: 8px 0;
}
.markdown-body ul,
.markdown-body ol {
  padding-left: 22px;
  margin: 8px 0;
}
.markdown-body li.task {
  list-style: none;
  margin-left: -18px;
}
.markdown-body blockquote {
  margin: 12px 0;
  padding: 8px 14px;
  color: var(--el-text-color-regular);
  background: var(--el-fill-color-light);
  border-left: 4px solid var(--el-color-primary-light-5);
}
.markdown-body table {
  border-collapse: collapse;
  width: 100%;
  margin: 12px 0;
  font-size: 13px;
}
.markdown-body th,
.markdown-body td {
  border: 1px solid var(--el-border-color);
  padding: 6px 10px;
  text-align: left;
  vertical-align: top;
}
.markdown-body th {
  background: var(--el-fill-color-light);
}
.markdown-body code {
  background: var(--el-fill-color);
  padding: 1px 5px;
  border-radius: 4px;
  font-size: 13px;
}
.markdown-body pre {
  background: var(--el-fill-color-light);
  padding: 12px;
  border-radius: 6px;
  overflow-x: auto;
}
.markdown-body pre code {
  background: none;
  padding: 0;
}
</style>
