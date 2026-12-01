<script setup lang="ts">
/**
 * 商品管理演示列表页（B03）；当前 api/admin-catalog 转发至本地 Mock 数据层。
 * 支持按关键词、分类、上下架状态筛选及分页查询，筛选条件同步至 URL 查询参数；
 * 提供商品新建/编辑跳转、提交审核/上架/下架状态流转及跳转索引同步功能。
 */
import { onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import AdminPageHeader from '@/components/admin/AdminPageHeader.vue'
import PageLoading from '@/components/common/PageLoading.vue'
import EmptyState from '@/components/common/EmptyState.vue'
import { listAdminProducts, listCategories, transitionProduct } from '@/api/admin-catalog'
import type { AdminCategory, AdminProductRow, ProductAdminStatus } from '@/types/admin-catalog'
import { PRODUCT_STATUS_LABEL } from '@/types/admin-catalog'

const route = useRoute()
const router = useRouter()

const loading = ref(true)
const busyId = ref('')
const items = ref<AdminProductRow[]>([])
const total = ref(0)
const categories = ref<AdminCategory[]>([])

/** 列表查询筛选及分页参数 */
const filters = reactive({
  q: '',
  categoryId: '',
  status: '' as ProductAdminStatus | '',
  page: 1,
  size: 10,
})

/**
 * 从当前路由 query 参数同步筛选与分页状态，保证刷新页面后可恢复筛选条件
 */
function syncFromRoute() {
  filters.q = typeof route.query.q === 'string' ? route.query.q : ''
  filters.categoryId = typeof route.query.categoryId === 'string' ? route.query.categoryId : ''
  filters.status = (typeof route.query.status === 'string' ? route.query.status : '') as
    | ProductAdminStatus
    | ''
  filters.page = Number(route.query.page || 1) || 1
  filters.size = Number(route.query.size || 10) || 10
}

/**
 * 将当前筛选与分页参数写入路由 query，触发路由监听并重新拉取数据
 */
function pushQuery() {
  router.replace({
    query: {
      q: filters.q || undefined,
      categoryId: filters.categoryId || undefined,
      status: filters.status || undefined,
      page: String(filters.page),
      size: String(filters.size),
    },
  })
}

/**
 * 根据筛选与分页参数调用商品管理 API 入口；当前读取本地演示库，更新列表数据与总数。
 */
async function load() {
  loading.value = true
  try {
    const res = await listAdminProducts({
      q: filters.q,
      categoryId: filters.categoryId || undefined,
      status: filters.status || undefined,
      page: filters.page,
      size: filters.size,
    })
    items.value = res.items
    total.value = res.total
  } finally {
    loading.value = false
  }
}

/**
 * 应用筛选条件查询：重置页码为第 1 页并更新 URL query
 */
function apply() {
  filters.page = 1
  pushQuery()
}

/**
 * 根据商品后台状态返回对应的状态标签样式类名
 * @param status 商品状态枚举值
 * @returns 状态标签 CSS 类名
 */
function statusTone(status: ProductAdminStatus) {
  if (status === 'ON_SALE') return 'status-tag--success'
  if (status === 'PENDING_REVIEW') return 'status-tag--warning'
  if (status === 'OFF_SALE') return 'status-tag--muted'
  return 'status-tag--info'
}

/**
 * 判断商品 MySQL 与 Elasticsearch 索引版本是否存在同步滞后
 * @param row 表格行数据
 * @returns 版本不一致时返回 true
 */
function lag(row: AdminProductRow | Record<string, unknown>) {
  const item = row as AdminProductRow
  return item.mysqlVersion !== item.esVersion
}

/**
 * 执行商品状态流转操作（提交审核 / 上架 / 下架），成功后刷新列表
 * @param row 目标商品行数据
 * @param action 流转动作类型
 */
async function act(row: AdminProductRow | Record<string, unknown>, action: 'submit' | 'publish' | 'off') {
  const item = row as AdminProductRow
  busyId.value = item.id
  try {
    await transitionProduct(item.id, action)
    ElMessage.success('状态已更新')
    await load()
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '操作失败')
  } finally {
    busyId.value = ''
  }
}

/**
 * 跳转至索引同步页面并携带当前商品 ID 作为检索条件
 * @param row 目标商品行数据
 */
function goSync(row: AdminProductRow | Record<string, unknown>) {
  router.push({ path: '/admin/catalog/sync', query: { q: (row as AdminProductRow).id } })
}

/**
 * 跳转至商品编辑页面
 * @param row 目标商品行数据
 */
function goEdit(row: AdminProductRow | Record<string, unknown>) {
  router.push(`/admin/catalog/products/${(row as AdminProductRow).id}/edit`)
}

/** 组件挂载时初始化筛选条件、加载分类下拉选项及首批商品列表 */
onMounted(async () => {
  syncFromRoute()
  categories.value = await listCategories()
  await load()
})

/** 监听路由 query 变化，同步筛选参数并重新加载商品列表 */
watch(
  () => route.query,
  () => {
    syncFromRoute()
    load()
  },
)
</script>

<template>
  <div class="page">
    <AdminPageHeader
      page-id="B03"
      title="商品列表"
      description="筛选写入 URL，刷新可恢复。版本差异表示 ES 尚未追上 MySQL，可前往索引同步重建。"
    >
      <template #actions>
        <el-button class="btn-brand" @click="router.push('/admin/catalog/products/new/edit')">
          新建商品
        </el-button>
      </template>
    </AdminPageHeader>

    <div class="filters">
      <el-input
        v-model="filters.q"
        clearable
        placeholder="标题 / 品牌 / ID"
        style="width: 220px"
        @keyup.enter="apply"
      />
      <el-select v-model="filters.categoryId" clearable placeholder="分类" style="width: 160px">
        <el-option v-for="c in categories" :key="c.id" :label="c.name" :value="c.id" />
      </el-select>
      <el-select v-model="filters.status" clearable placeholder="状态" style="width: 140px">
        <el-option
          v-for="(label, key) in PRODUCT_STATUS_LABEL"
          :key="key"
          :label="label"
          :value="key"
        />
      </el-select>
      <el-button class="btn-brand" @click="apply">查询</el-button>
    </div>

    <PageLoading v-if="loading" text="加载商品…" />
    <EmptyState
      v-else-if="!items.length"
      title="无匹配商品"
      description="调整筛选条件后重试。"
      action-text="清空筛选"
      @action="
        () => {
          filters.q = ''
          filters.categoryId = ''
          filters.status = ''
          apply()
        }
      "
    />
    <div v-else class="panel">
      <el-table :data="items">
        <el-table-column label="商品" min-width="240">
          <template #default="{ row }">
            <div class="product">
              <img :src="row.cover" :alt="row.title" />
              <div>
                <strong>{{ row.title }}</strong>
                <p class="typo-caption">{{ row.id }} · ¥{{ row.price }}</p>
              </div>
            </div>
          </template>
        </el-table-column>
        <el-table-column prop="brand" label="品牌" width="110" />
        <el-table-column prop="categoryName" label="分类" width="110" />
        <el-table-column prop="skuCount" label="SKU" width="70" />
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <span class="status-tag" :class="statusTone(row.status as ProductAdminStatus)">
              {{ PRODUCT_STATUS_LABEL[row.status as ProductAdminStatus] }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="版本" width="120">
          <template #default="{ row }">
            <span class="mono" :class="{ lag: lag(row) }">
              MySQL {{ row.mysqlVersion }} / ES {{ row.esVersion }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="更新时间" width="160">
          <template #default="{ row }">
            <span class="mono">{{ new Date(row.updatedAt).toLocaleString('zh-CN') }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="280" fixed="right">
          <template #default="{ row }">
            <el-button text type="primary" @click="goEdit(row)">编辑</el-button>
            <el-button
              v-if="row.status === 'DRAFT' || row.status === 'OFF_SALE'"
              text
              type="primary"
              :loading="busyId === row.id"
              @click="act(row, 'submit')"
            >
              提交审核
            </el-button>
            <el-button
              v-if="row.status === 'PENDING_REVIEW' || row.status === 'OFF_SALE'"
              text
              type="primary"
              :loading="busyId === row.id"
              @click="act(row, 'publish')"
            >
              上架
            </el-button>
            <el-button
              v-if="row.status === 'ON_SALE'"
              text
              type="danger"
              :loading="busyId === row.id"
              @click="act(row, 'off')"
            >
              下架
            </el-button>
            <el-button text @click="goSync(row)">同步</el-button>
          </template>
        </el-table-column>
      </el-table>

      <div class="pager">
        <el-pagination
          background
          layout="total, prev, pager, next"
          :total="total"
          :current-page="filters.page"
          :page-size="filters.size"
          @current-change="
            (p: number) => {
              filters.page = p
              pushQuery()
            }
          "
        />
      </div>
    </div>
  </div>
</template>

<style scoped>
.filters {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  margin-bottom: 14px;
  padding: 14px;
  background: var(--bg-surface);
  border: 1px solid var(--border);
  border-radius: 10px;
}

.panel {
  background: var(--bg-surface);
  border: 1px solid var(--border);
  border-radius: 10px;
  padding: 8px;
}

.product {
  display: flex;
  gap: 10px;
  align-items: center;
}

.product img {
  width: 48px;
  height: 48px;
  object-fit: cover;
  border-radius: 6px;
  background: var(--bg-muted);
}

.product strong {
  display: block;
  font-size: 14px;
}

.product p {
  margin: 2px 0 0;
}

.mono {
  font-family: var(--font-mono);
  font-size: 11px;
  color: var(--ink-secondary);
}

.mono.lag {
  color: var(--warning);
  font-weight: 700;
}

.pager {
  display: flex;
  justify-content: flex-end;
  padding: 12px 8px 4px;
}
</style>
