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

const app = createApp(App)
const pinia = createPinia()

registerElementPlus(app)
app.directive('lazyLoad', vLazyLoad)
app.use(pinia)

const settingsStore = useSettingsStore()
settingsStore.initSettings()

app.use(router)
app.mount('#app')
