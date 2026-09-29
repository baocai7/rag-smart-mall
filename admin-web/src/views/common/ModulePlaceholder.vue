<script setup lang="ts">
/**
 * 通用占位组件（诚实占位，不伪造数据）。
 *
 * 两种用法：
 * 1. **原型页占位**（主要用法）：`mall-ui-prototype/admin/*.html` 中的页面在 admin-web 有路由骨架、
 *    但后端接口尚未开放时，统一复用本组件，通过路由 `meta` 显示当前模块名与对应原型文件，
 *    避免为每个页面各写一个 .vue。
 * 2. **无原型页的占位**：某些菜单项（如框架自带的「角色管理」「菜单管理」）后端同样没有接口，
 *    但**原型里也没有对应页面**。此时不传 `prototypePage`，组件不显示原型对照，
 *    只如实说明「尚未接入后端」——避免出现指向不存在原型文件的假陈述。
 *
 * 读取的路由 meta：
 * - `title`          菜单 / 模块名（如「索引同步」）
 * - `prototypeGroup` 所属原型分组名（如「商品与目录」），用作 `.micro` 眉题；可省
 * - `prototypePage`  对应原型文件名（如 `index-sync.html`）；**可省**，省略时不显示原型对照
 */
import { computed } from 'vue'
import { useRoute } from 'vue-router'

const route = useRoute()

const group = computed<string>(() => (route.meta.prototypeGroup as string) || '')
const title = computed<string>(() => (route.meta.title as string) || '')
const prototypePage = computed<string>(() => (route.meta.prototypePage as string) || '')
const hasPrototype = computed<boolean>(() => prototypePage.value.length > 0)
</script>

<template>
  <div class="admin-page">
    <div class="admin-top">
      <div>
        <span v-if="group" class="micro">{{ group }}</span>
        <h1 class="h1">{{ title }}</h1>
      </div>
    </div>

    <div class="card panel">
      <div class="notice notice--info">
        <div class="notice__body">
          <div class="notice__title">该模块尚未接入后端</div>
          <div class="notice__desc">
            <template v-if="hasPrototype">
              页面骨架已按 UI 原型（mall-ui-prototype/admin/{{ prototypePage }}）铺出；
            </template>
            该模块的后端接口尚未开放，因此暂无数据与操作可展示。
          </div>
        </div>
      </div>
      <p v-if="hasPrototype" class="caption">
        对照原型文件：mall-ui-prototype/admin/{{ prototypePage }}
      </p>
    </div>
  </div>
</template>
