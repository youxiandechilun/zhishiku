<template>
  <div class="pagination">
    <el-pagination
      v-model:current-page="pageNum"
      v-model:page-size="pageSize"
      :total="total"
      :page-sizes="pageSizes"
      layout="total, sizes, prev, pager, next, jumper"
      background
      @size-change="onSizeChange"
      @current-change="$emit('change')"
    />
  </div>
</template>

<script setup>
const props = defineProps({
  total: { type: Number, default: 0 },
  pageSizes: { type: Array, default: () => [10, 20, 50, 100] }
})
const emit = defineEmits(['change'])
const pageNum = defineModel('pageNum', { type: Number, default: 1 })
const pageSize = defineModel('pageSize', { type: Number, default: 10 })

function onSizeChange() {
  pageNum.value = 1
  emit('change')
}
</script>

<style scoped>
.pagination {
  display: flex;
  justify-content: center;
  padding: 16px 0 4px;
}
</style>
