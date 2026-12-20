import { createApp } from 'vue'
import App from './App.vue'
import router from './router'
import { createPinia } from 'pinia'
import piniaPluginPersistedstate from 'pinia-plugin-persistedstate'
import ElementPlus from 'element-plus'
import 'element-plus/dist/index.css'
// KaTeX 公式样式：AI 回答里的行内/块级公式依赖它排版
import 'katex/dist/katex.min.css'
import { permission, role } from './directives/permission'
import './style.css'
import './styles/card-pages.css'
// 埋点 SDK：import 一次即激活全局采集与批量上报
import './utils/track'

const app = createApp(App)
const pinia = createPinia()
pinia.use(piniaPluginPersistedstate)
app.use(pinia)
app.use(router)
app.use(ElementPlus)
// 全局注册按钮级权限指令 v-permission 与 v-role
app.directive('permission', permission)
app.directive('role', role)
app.mount('#app')
