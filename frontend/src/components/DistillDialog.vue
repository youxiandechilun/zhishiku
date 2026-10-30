<template>
  <SkillComposeDialog ref="dialog" @submitted="emit('submitted', $event)" />
</template>
<script setup>
import { ref } from 'vue'
import SkillComposeDialog from './SkillComposeDialog.vue'
const emit = defineEmits(['submitted'])
const dialog = ref()
function open(options) { return dialog.value.open(options) }
defineExpose({ open })
</script>
