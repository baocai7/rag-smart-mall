/**
 * 管理端前端应用入口文件
 * 负责创建 Vue 应用实例，注册 Pinia、Element Plus、自定义指令、初始化系统设置，并挂载路由与根组件
 */
import { createApp } from 'vue'
import { createPinia } from 'pinia'
import 'element-plus/dist/index.css'
import 'element-plus/theme-chalk/dark/css-vars.css'
import './styles/global.scss'
import App from './App.vue'
import router from './router'
import { vLazyLoad } from './directives/lazyLoad'
import { registerElementPlus } from './plugins/element-plus'
import { useSettingsStore } from '@/stores/settings'

// 创建 Vue 应用与 Pinia 状态管理实例
const app = createApp(App)
const pinia = createPinia()

// 注册 Element Plus 组件、图标及消息全局属性
registerElementPlus(app)
// 注册图片懒加载指令 v-lazy-load
app.directive('lazyLoad', vLazyLoad)
app.use(pinia)

// 在挂载路由前初始化本地持久化的主题/布局等系统设置
const settingsStore = useSettingsStore()
settingsStore.initSettings()

// 安装路由并挂载应用到 DOM
app.use(router)
app.mount('#app')
