import { reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'

/**
 * 列表页通用逻辑：筛选、分页、多选、批量删除
 *
 * @param fetcher   (query) => Promise<{ total, rows }>
 * @param defaults  默认筛选条件
 */
export function useTable(fetcher, defaults = {}) {
  const query = reactive({ pageNum: 1, pageSize: 10, ...defaults })
  const dateRange = ref([])
  const rows = ref([])
  const total = ref(0)
  const loading = ref(false)
  const selection = ref([])

  watch(dateRange, (v) => {
    query.beginDate = v?.[0] || undefined
    query.endDate = v?.[1] || undefined
  })

  async function load(silent = false) {
    if (!silent) loading.value = true
    try {
      const params = Object.fromEntries(
        Object.entries(query).filter(([, v]) => v !== '' && v !== null && v !== undefined)
      )
      const res = await fetcher(params)
      rows.value = res.rows
      total.value = res.total
      // 当前页被删空时回到上一页
      if (res.rows.length === 0 && query.pageNum > 1 && res.total > 0) {
        query.pageNum -= 1
        return load(silent)
      }
    } finally {
      loading.value = false
    }
  }

  function search() {
    query.pageNum = 1
    load()
  }

  function reset() {
    Object.keys(query).forEach((k) => {
      if (!['pageNum', 'pageSize'].includes(k)) query[k] = defaults[k]
    })
    dateRange.value = []
    search()
  }

  function onSelectionChange(list) {
    selection.value = list
  }

  /** 二次确认后删除；ids 不传则删除已勾选 */
  async function confirmRemove(remover, ids, what = '选中的记录') {
    const list = ids || selection.value.map((r) => r.id)
    if (!list.length) return ElMessage.warning('请先勾选要删除的记录')
    if (!(await confirm(`确定删除${what}吗？删除后不可恢复。`, '删除确认'))) return
    await remover(list)
    ElMessage.success('删除成功')
    load()
  }

  return { query, dateRange, rows, total, loading, selection, load, search, reset, onSelectionChange, confirmRemove }
}

/** 二次确认，点取消返回 false */
export async function confirm(message, title = '提示', confirmButtonText = '确定') {
  try {
    await ElMessageBox.confirm(message, title, { type: 'warning', confirmButtonText, cancelButtonText: '取消' })
    return true
  } catch {
    return false
  }
}
