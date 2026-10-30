import { createApp } from 'vue'
import ElementPlus from 'element-plus'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import 'element-plus/dist/index.css'
import * as ElementPlusIconsVue from '@element-plus/icons-vue'

import App from './App.vue'
import router from './router'
import './styles/index.css'

const app = createApp(App)
for (const [key, component] of Object.entries(ElementPlusIconsVue)) {
  app.component(key, component)
}
// 接口错误已由请求拦截器提示，这里只输出真正的程序错误
app.config.errorHandler = (err) => {
  if (!err?.handled) console.error(err)
}
window.addEventListener('unhandledrejection', (e) => {
  if (e.reason?.handled) e.preventDefault()
})
app.use(ElementPlus, { locale: zhCn })
app.use(router)
app.mount('#app')
