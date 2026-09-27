<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import AuthedImage from '@/components/AuthedImage/index.vue'
import { adminCategoryApi } from '@/api/admin-category'
import type { AdminCategoryResponse } from '@/api/admin-category'
import { adminProductApi, PRODUCT_STATUSES, productStatusLabel } from '@/api/admin-product'
import type { AdminProductItem } from '@/api/admin-product'
import { resolveApiErrorMessage } from '@/api/error-messages'

/**
 * 商品管理（列表）。
 *
 * 对应原型 `mall-ui-prototype/admin/products.html`。
 *
 * 后端只开放 `GET /admin/products` 分页列表与 `GET /admin/products/{id}` 详情，
 * **没有**商品的增 / 改 / 删 / 上下架 / 索引同步接口，因此：
 * - 「新建商品 / 批量导入」与行内的「下架 / 重新上架 / 同步」一律 disabled + tooltip 说明原因；
 * - 原型的「价格区间」实为单一 `price`，列名改「价格」；
 * - 原型的「库存」列后端没给（只有 `skuCount`），改列「SKU 数」；
 * - 原型的「索引：已同步 / 待同步」没有依据，改为展示真实的 `esVersion`（`0` 记为「未索引」）。
 *
 * 查询参数不做前端校验（超出范围的值由后端统一返回 `ERR-001`），
 * 只对 `q` 的长度上限（200）在输入框上做提示。
 */

/** 每页条数：与后端缺省值一致（页面不提供切换入口） */
const PAGE_SIZE = 20

/** 分页 chip 最多同时展示的页码数（避免页数多时撑爆一行） */
const MAX_PAGE_CHIPS = 5

/** 关键词长度上限（后端 `@Size(max = 200)`） */
const KEYWORD_MAX_LENGTH = 200

const router = useRouter()

const loading = ref(false)
const items = ref<AdminProductItem[]>([])
const total = ref(0)
const page = ref(1)
const size = ref(PAGE_SIZE)

const categories = ref<AdminCategoryResponse[]>([])

/** 筛选条件：空字符串 = 不传该参数（「全部分类」/「全部状态」） */
const filters = reactive({
  q: '',
  categoryId: '',
  status: '',
})

const totalPage = computed<number>(() => Math.max(1, Math.ceil(total.value / size.value)))

const rangeText = computed<string>(
  () => `共 ${total.value} 个商品 · 第 ${page.value}/${totalPage.value} 页`,
)

/** 当前页附近的页码窗口（总页数不多时全量展示） */
const pageNumbers = computed<number[]>(() => {
  const last = totalPage.value
  if (last <= MAX_PAGE_CHIPS) {
    return Array.from({ length: last }, (_, index) => index + 1)
  }

  let start = Math.max(1, page.value - Math.floor(MAX_PAGE_CHIPS / 2))
  const end = Math.min(last, start + MAX_PAGE_CHIPS - 1)
  start = Math.max(1, end - MAX_PAGE_CHIPS + 1)
  return Array.from({ length: end - start + 1 }, (_, index) => start + index)
})

/**
 * el-table 插槽的 `row` 被 Element Plus 标注为宽泛的 `DefaultRow`，
 * 这里统一收窄回具体响应类型，避免模板里重复写类型断言。
 */
function asProduct(row: unknown): AdminProductItem {
  return row as AdminProductItem
}

/** 状态 → `.tag` 修饰类（未收录的状态回退中性灰，不臆造语义） */
function statusTagClass(status: string): string {
  switch (status) {
    case 'ON_SALE':
      return 'tag--green'
    case 'PENDING_REVIEW':
      return 'tag--amber'
    default:
      // DRAFT / OFF_SALE 以及未知取值统一走中性灰
      return 'tag--gray'
  }
}

/** 统一的错误提示：经 `error-messages` 映射后端错误码为中文，未命中回退后端原文 */
function notifyError(error: unknown, fallback: string): void {
  ElMessage.error(resolveApiErrorMessage(error, fallback))
}

/** 加载当前页；失败只提示，不抛给调用方，避免炸页面 */
async function loadProducts(): Promise<void> {
  loading.value = true
  try {
    const result = await adminProductApi.listProducts({
      q: filters.q.trim() || undefined,
      categoryId: filters.categoryId || undefined,
      status: filters.status || undefined,
      page: page.value,
      size: size.value,
    })
    items.value = result.items
    total.value = result.total
    // 后端会回显实际生效的 page / size，以响应为准，避免页码与后端不一致
    if (result.page >= 1) page.value = result.page
    if (result.size >= 1) size.value = result.size
  } catch (error) {
    console.error('[catalog] 加载商品列表失败：', error)
    notifyError(error, '加载商品列表失败')
    items.value = []
    total.value = 0
  } finally {
    loading.value = false
  }
}

/** 加载分类下拉选项（失败不阻塞列表展示） */
async function loadCategories(): Promise<void> {
  try {
    categories.value = await adminCategoryApi.listCategories()
  } catch (error) {
    console.error('[catalog] 加载分类列表失败：', error)
    notifyError(error, '加载分类列表失败')
  }
}

/** 查询：条件变化必须回到第 1 页 */
async function handleSearch(): Promise<void> {
  page.value = 1
  await loadProducts()
}

async function handleReset(): Promise<void> {
  filters.q = ''
  filters.categoryId = ''
  filters.status = ''
  page.value = 1
  await loadProducts()
}

async function goToPage(target: number): Promise<void> {
  if (loading.value) return
  if (target < 1 || target > totalPage.value || target === page.value) return
  page.value = target
  await loadProducts()
}

function goDetail(row: AdminProductItem): void {
  void router.push({ name: 'CatalogProductDetail', params: { productId: row.id } })
}

onMounted(() => {
  void loadCategories()
  void loadProducts()
})
</script>

<template>
  <div class="admin-page">
    <div class="admin-top">
      <div>
        <span class="micro">商品与目录</span>
        <h1 class="h1">商品管理</h1>
        <p class="caption">查看商品目录（SPU / SKU / 媒体）；写操作尚未开放，本页为只读。</p>
      </div>
      <div class="admin-top__actions">
        <!-- 后端无商品写入接口，按钮置灰并说明原因（disabled 按钮不派发事件，故包一层 span 让 tooltip 生效） -->
        <el-tooltip content="后端尚未提供商品写入接口" placement="top">
          <span class="disabled-action">
            <button type="button" class="btn btn--ghost" disabled>批量导入</button>
          </span>
        </el-tooltip>
        <el-tooltip content="后端尚未提供商品写入接口" placement="top">
          <span class="disabled-action">
            <button type="button" class="btn btn--primary" disabled>＋ 新建商品</button>
          </span>
        </el-tooltip>
      </div>
    </div>

    <div class="notice notice--info">
      <div class="notice__body">
        <div class="notice__title">商品目前为只读</div>
        <div class="notice__desc">
          后端仅提供列表与详情接口，新建 / 编辑 / 上下架 / 索引同步尚未开放；
          原型中的「价格区间」「库存」因接口未提供已相应调整（改为单一价格与 SKU 数）。
        </div>
      </div>
    </div>

    <!-- 筛选栏 -->
    <div class="card panel filter-bar">
      <el-input
        v-model="filters.q"
        class="filter-q"
        placeholder="搜索商品名 / SPU 编码"
        :maxlength="KEYWORD_MAX_LENGTH"
        clearable
        @keyup.enter="handleSearch"
      />
      <el-select v-model="filters.categoryId" class="filter-select" placeholder="全部分类">
        <el-option label="全部分类" value="" />
        <el-option
          v-for="category in categories"
          :key="category.id"
          :label="category.name"
          :value="category.id"
        />
      </el-select>
      <el-select v-model="filters.status" class="filter-select" placeholder="全部状态">
        <el-option label="全部状态" value="" />
        <el-option
          v-for="status in PRODUCT_STATUSES"
          :key="status.value"
          :label="status.label"
          :value="status.value"
        />
      </el-select>
      <button
        type="button"
        class="btn btn--primary btn--sm"
        :disabled="loading"
        @click="handleSearch"
      >
        查询
      </button>
      <button
        type="button"
        class="btn btn--ghost btn--sm"
        :disabled="loading"
        @click="handleReset"
      >
        重置
      </button>
    </div>

    <div class="card table-card">
      <el-table v-loading="loading" :data="items" row-key="id" style="width: 100%">
        <el-table-column label="商品" min-width="280">
          <template #default="{ row }">
            <div class="t-product">
              <span class="t-product__thumb">
                <!-- cover 是需鉴权的路径，不能直接塞进 img，交给 AuthedImage 以 blob 取回 -->
                <AuthedImage :src="row.cover" :alt="row.title" />
              </span>
              <div class="t-product__body">
                <strong>{{ row.title }}</strong>
                <p class="caption">{{ row.productNo }} · {{ row.skuCount }} 个 SKU</p>
              </div>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="分类" min-width="140" show-overflow-tooltip>
          <template #default="{ row }">
            <span>{{ row.categoryName || '—' }}</span>
          </template>
        </el-table-column>

        <el-table-column label="品牌" min-width="120" show-overflow-tooltip>
          <template #default="{ row }">
            <span>{{ row.brand || '—' }}</span>
          </template>
        </el-table-column>

        <!-- 列表接口只给单一 price，故不叫「价格区间」 -->
        <el-table-column label="价格" width="120" align="right">
          <template #default="{ row }">
            <span>{{ row.price ? `¥${row.price}` : '—' }}</span>
          </template>
        </el-table-column>

        <!-- 原型此列为「库存」，但列表接口没有库存字段，改为真实的 SKU 数 -->
        <el-table-column label="SKU 数" width="100" align="center">
          <template #default="{ row }">
            <span>{{ row.skuCount }}</span>
          </template>
        </el-table-column>

        <el-table-column label="状态" width="110" align="center">
          <template #default="{ row }">
            <span class="tag" :class="statusTagClass(row.status)">
              {{ productStatusLabel(row.status) }}
            </span>
          </template>
        </el-table-column>

        <!-- 只有 esVersion 这一个依据，故只如实展示版本号，不断言「已同步」 -->
        <el-table-column label="索引" width="110" align="center">
          <template #default="{ row }">
            <span v-if="row.esVersion > 0" class="caption">ES v{{ row.esVersion }}</span>
            <span v-else class="tag tag--gray">未索引</span>
          </template>
        </el-table-column>

        <el-table-column label="操作" width="230" fixed="right">
          <template #default="{ row }">
            <button
              type="button"
              class="btn btn--text btn--sm"
              @click="goDetail(asProduct(row))"
            >
              详情
            </button>

            <!-- 行内状态变更与索引同步均无接口，一律 disabled + tooltip -->
            <el-tooltip
              v-if="row.status === 'ON_SALE'"
              content="后端尚未提供上下架接口"
              placement="top"
            >
              <span class="disabled-action">
                <button type="button" class="btn btn--text btn--sm btn--danger-text" disabled>
                  下架
                </button>
              </span>
            </el-tooltip>
            <el-tooltip
              v-else-if="row.status === 'OFF_SALE'"
              content="后端尚未提供上下架接口"
              placement="top"
            >
              <span class="disabled-action">
                <button type="button" class="btn btn--text btn--sm" disabled>重新上架</button>
              </span>
            </el-tooltip>

            <el-tooltip content="后端尚未提供索引同步接口" placement="top">
              <span class="disabled-action">
                <button type="button" class="btn btn--text btn--sm" disabled>同步</button>
              </span>
            </el-tooltip>
          </template>
        </el-table-column>

        <template #empty>
          <el-empty description="暂无商品数据" />
        </template>
      </el-table>
    </div>

    <!-- 分页：原型为「共 N 个商品 · 第 X/Y 页」+ .chips 里的 .chip 按钮 -->
    <div class="pager">
      <span class="caption">{{ rangeText }}</span>
      <div class="chips">
        <button
          type="button"
          class="chip"
          :disabled="loading || page <= 1"
          @click="goToPage(page - 1)"
        >
          上一页
        </button>
        <button
          v-for="target in pageNumbers"
          :key="target"
          type="button"
          class="chip"
          :class="{ active: target === page }"
          :disabled="loading"
          @click="goToPage(target)"
        >
          {{ target }}
        </button>
        <button
          type="button"
          class="chip"
          :disabled="loading || page >= totalPage"
          @click="goToPage(page + 1)"
        >
          下一页
        </button>
      </div>
    </div>
  </div>
</template>

<style scoped>
/* 筛选栏：原型是 .card.panel 内一行 flex 的输入框 + 下拉 + 按钮 */
.filter-bar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 14px;
  margin-bottom: 16px;
}

.filter-q {
  width: 240px;
}

.filter-select {
  width: 180px;
}

/* disabled 按钮不派发鼠标事件，包一层 span 让 tooltip 仍可触发 */
.disabled-action {
  display: inline-flex;
}

/* 列表内「缩略图 + 名称」单元格：给 AuthedImage 一个固定尺寸容器 */
.t-product__thumb {
  flex: 0 0 auto;
  width: 46px;
  height: 46px;
  overflow: hidden;
  border-radius: var(--r-sm);
}

.t-product__body {
  min-width: 0;
}

.t-product__body strong {
  font-weight: 700;
}

/* 表格行内危险操作：文字按钮的红色态 */
.btn--danger-text {
  color: var(--danger);
}

.btn--danger-text:hover {
  color: var(--danger);
  background: var(--danger-soft);
}

/* 分页行：左侧文案 + 右侧 .chips */
.pager {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 14px;
  margin-top: 14px;
}
</style>
