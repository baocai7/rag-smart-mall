<script setup lang="ts">
/**
 * 原型页占位组件（诚实占位，不伪造数据）。
 *
 * 用途：`mall-ui-prototype/admin/*.html` 中的页面在 admin-web 有路由骨架、但后端接口尚未开放时，
 * 统一复用本组件，通过路由 `meta` 显示当前模块名与对应原型文件，避免为每个页面各写一个 .vue。
 *
 * 读取的路由 meta：
 * - `title`          菜单 / 模块名（如「索引同步」）
 * - `prototypeGroup` 所属原型分组名（如「商品与目录」），用作 `.micro` 眉题
 * - `prototypePage`  对应原型文件名（如 `index-sync.html`），用于对照
 */
import { computed } from 'vue'
import { useRoute } from 'vue-router'

const route = useRoute()

const group = computed<string>(() => (route.meta.prototypeGroup as string) || '')
const title = computed<string>(() => (route.meta.title as string) || '')
const prototypePage = computed<string>(() => (route.meta.prototypePage as string) || '')
</script>

<template>
  <div class="admin-page">
    <div class="admin-top">
      <div>
        <span class="micro">{{ group }}</span>
        <h1 class="h1">{{ title }}</h1>
      </div>
    </div>

    <div class="card panel">
      <div class="notice notice--info">
        <div class="notice__body">
          <div class="notice__title">该模块尚未接入后端</div>
          <div class="notice__desc">
            页面骨架已按 UI 原型（mall-ui-prototype/admin/{{ prototypePage }}）铺出；
            该模块的后端接口尚未开放，因此暂无数据与操作可展示。
          </div>
        </div>
      </div>
      <p class="caption">对照原型文件：mall-ui-prototype/admin/{{ prototypePage }}</p>
    </div>
  </div>
</template>
