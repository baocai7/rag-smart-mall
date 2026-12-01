import { createRouter, createWebHistory } from 'vue-router'
import { routes } from './routes'
import { installGuards } from './guards'

/** 使用部署 BASE_URL 下的 HTML5 路由，切页滚动到顶部；直接刷新深层地址需宿主提供回退入口。 */
const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  scrollBehavior: () => ({ top: 0 }),
  routes,
})

installGuards(router)

export default router
