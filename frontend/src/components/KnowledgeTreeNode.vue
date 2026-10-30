<template>
  <li :class="['vault-tree-node', { 'is-folder': node.folder }]" :style="{ '--tree-depth': depth }" role="none">
    <button class="vault-tree-row" :class="{ 'is-current': selected === node.key, 'is-dragging': draggedKey === node.key, 'is-drop-target': dropTargetKey === node.key }" :style="{ paddingLeft: `${8 + depth * 16}px` }"
      role="treeitem" :aria-expanded="node.folder ? open : undefined" :aria-selected="selected === node.key"
      :title="node.document?.path || node.path" :draggable="node.document?.movable !== false" @click="activate" @keydown.right.prevent="setOpen(true)" @keydown.left.prevent="setOpen(false)" @keydown.f2.prevent="$emit('rename', node)" @contextmenu.prevent.stop="$emit('context-menu', { node, event: $event })"
      @dragstart.stop="$emit('drag-start', { node, event: $event })" @dragend="$emit('drag-end')" @dragover.prevent.stop="$emit('drag-over', { node, event: $event })" @drop.prevent.stop="$emit('drop', { node, event: $event })">
      <ChevronRight class="tree-chevron" :class="{ 'is-open': open, 'is-invisible': !node.folder }" :size="12" />
      <span class="tree-file-name">{{ node.folder ? node.label : node.label.replace(/\.md$/i, '') }}</span>
    </button>
    <ul v-if="node.folder && open" role="group">
      <KnowledgeTreeNode v-for="child in node.children" :key="child.key" :node="child" :depth="depth + 1" :selected="selected" :expanded="expanded" :dragged-key="draggedKey" :drop-target-key="dropTargetKey" @open="$emit('open', $event)" @select="$emit('select', $event)" @toggle="(key, value) => $emit('toggle', key, value)" @context-menu="$emit('context-menu', $event)" @rename="$emit('rename', $event)" @drag-start="$emit('drag-start', $event)" @drag-end="$emit('drag-end')" @drag-over="$emit('drag-over', $event)" @drop="$emit('drop', $event)" />
    </ul>
  </li>
</template>

<script setup>
import { computed } from 'vue'
import { ChevronRight } from '@lucide/vue'
const props = defineProps({ node: Object, depth: { type: Number, default: 0 }, selected: String, expanded: Object, draggedKey: String, dropTargetKey: String })
const emit = defineEmits(['open', 'toggle', 'select', 'context-menu', 'rename', 'drag-start', 'drag-end', 'drag-over', 'drop'])
const open = computed(() => props.expanded.has(props.node.key))
function setOpen(value) { if (props.node.folder) emit('toggle', props.node.key, value) }
function activate() { emit('select', props.node.key); props.node.folder ? setOpen(!open.value) : emit('open', props.node.key) }
</script>
