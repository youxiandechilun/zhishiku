import axios from 'axios'
import { ElMessage } from 'element-plus'

const request = axios.create({
  baseURL: '/api',
  timeout: 60000
})

// 后端统一返回 { code, msg, data }，这里直接解包成 data
request.interceptors.response.use(
  (res) => {
    if (res.config.responseType === 'blob') return res
    const { code, msg, data } = res.data
    if (code === 200) return data
    if (!res.config.silent) ElMessage.error(msg || '操作失败')
    return Promise.reject(handled(new Error(msg)))
  },
  (err) => {
    const msg = err.code === 'ECONNABORTED' ? '请求超时，请稍后重试' : '无法连接服务，请确认后端已启动'
    if (!err.config?.silent) ElMessage.error(msg)
    return Promise.reject(handled(err))
  }
)

/** 已经提示过用户的错误，全局错误处理里不再重复输出 */
function handled(err) {
  err.handled = true
  return err
}

export default request

/** 后端媒体文件地址 */
export function mediaUrl(rel) {
  return rel ? `/media/${rel}` : ''
}
