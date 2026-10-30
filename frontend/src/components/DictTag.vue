<template>
  <el-tag :type="item.type" size="small" disable-transitions>{{ item.label }}</el-tag>
</template>

<script setup>
import { computed } from 'vue'

const props = defineProps({
  dict: { type: Object, required: true },
  value: { type: String, default: '' }
})
const item = computed(() => props.dict[props.value] || { label: props.value || '-', type: 'info' })
</script>
