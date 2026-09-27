<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import AuthedImage from '@/components/AuthedImage/index.vue'
import { adminProductApi, productStatusLabel } from '@/api/admin-product'
import type { AdminProductDetailResponse, AdminProductSku } from '@/api/admin-product'
import { resolveApiErrorMessage } from '@/api/error-messages'

/**
 * 商品详情（**只读**）。
 *
 * 布局参考原型 `mall-ui-prototype/admin/product-edit.html`（左栏信息 / 右栏媒体 + 版本，1fr / 380px 两栏），
 * 但后端**没有商品写接口**，因此原型的可编辑表单在这里一律改为只读展示
 * （`el-descriptions` / 静态文本 / 只读表格），不渲染「看起来能改、点了不保存」的输入框。
 *
 * 与契约相关的两点：
 * - `usageSummary` 后端目前**恒为空字符串**，为空时该区块整体不渲染（不编造内容）；
 * - `media[].url` 与 `cover` 都是**需鉴权的路径**，故统一交 `AuthedImage` 取 blob 展示。
 */

const route = useRoute()
const router = useRouter()

const loading = ref(false)
const notFound = ref(false)
const errorMessage = ref('')
const product = ref<AdminProductDetailResponse | null>(null)

const productId = computed<string>(() => String(route.params.productId ?? ''))

const pageTitle = computed<string>(() => {
  if (notFound.value) return '商品不存在'
  return product.value?.title || '商品详情'
})

const sellingPoints = computed<string[]>(() => product.value?.sellingPoints ?? [])

/** 状态 → `.tag` 修饰类（与列表页口径一致；未收录的状态回退中性灰） */
function statusTagClass(status: string): string {
  switch (status) {
    case 'ON_SALE':
      return 'tag--green'
    case 'PENDING_REVIEW':
      return 'tag--amber'
    default:
      return 'tag--gray'
  }
}

/**
 * el-table 插槽的 `row` 被 Element Plus 标注为宽泛的 `DefaultRow`，
 * 这里统一收窄回具体响应类型。
 */
function asSku(row: unknown): AdminProductSku {
  return row as AdminProductSku
}

/** 规格组合 → 「值1 / 值2」；无规格时给占位符 */
function specsText(sku: AdminProductSku): string {
  const values = Object.values(sku.specs ?? {})
  return values.length > 0 ? values.join(' / ') : '—'
}

/**
 * 后端时间为 `LocalDateTime.toString()`：形如 `2026-09-20T18:12`
 * 或 `2026-09-27T15:31:53.277`。直接展示会出现 `T` 与毫秒尾巴，这里格式化为
 * `2026-09-20 18:12`（秒/毫秒非零时保留到秒）。
 */
function formatDateTime(value: string): string {
  if (!value) return '—'
  const [date, time = ''] = value.split('T')
  const withoutMillis = time.split('.')[0]
  if (!withoutMillis) return date
  // 秒为 0 时只显示到分钟（如 `18:12:00` → `18:12`）
  const clock = withoutMillis.endsWith(':00')
    ? withoutMillis.slice(0, -3)
    : withoutMillis
  return `${date} ${clock}`
}

/** 读取错误上的业务码（`apiClient` 的 BusinessError 挂在 error 上，HTTP 错误在 response.data 里） */
function errorCodeOf(error: unknown): string | undefined {
  const err = (error ?? {}) as {
    code?: unknown
    response?: { data?: { code?: unknown } }
  }
  const code = err.response?.data?.code ?? err.code
  return typeof code === 'string' && code ? code : undefined
}

/** 商品不存在：后端返回 404 + `ERR-005` */
function isNotFound(error: unknown): boolean {
  const status = ((error ?? {}) as { response?: { status?: number } }).response?.status
  return errorCodeOf(error) === 'ERR-005' || status === 404
}

/** 加载详情；失败只提示，不抛给调用方 */
async function loadDetail(): Promise<void> {
  const id = productId.value
  if (!id) {
    notFound.value = true
    errorMessage.value = '缺少商品 ID，无法加载详情。'
    return
  }

  loading.value = true
  notFound.value = false
  errorMessage.value = ''

  try {
    product.value = await adminProductApi.getProductDetail(id)
  } catch (error) {
    console.error('[catalog] 加载商品详情失败：', error)
    product.value = null
    if (isNotFound(error)) {
      // 404 用页面内的空态承接，不再额外弹提示
      notFound.value = true
      errorMessage.value = '该商品不存在或已被删除，请返回列表重新选择。'
    } else {
      errorMessage.value = resolveApiErrorMessage(error, '加载商品详情失败')
      ElMessage.error(errorMessage.value)
    }
  } finally {
    loading.value = false
  }
}

function goBack(): void {
  void router.push('/catalog/products')
}

onMounted(() => {
  void loadDetail()
})
</script>

<template>
  <div class="admin-page">
    <div class="admin-top">
      <div>
        <span class="micro">商品与目录</span>
        <h1 class="h1">{{ pageTitle }}</h1>
        <p class="caption">
          {{ product ? `SPU ${product.productNo}` : '商品详情（只读）' }}
        </p>
      </div>
      <div class="admin-top__actions">
        <span v-if="product" class="tag" :class="statusTagClass(product.status)">
          {{ productStatusLabel(product.status) }}
        </span>
        <button type="button" class="btn btn--ghost" @click="goBack">返回列表</button>
      </div>
    </div>

    <div class="notice notice--info">
      <div class="notice__body">
        <div class="notice__title">本页为只读详情</div>
        <div class="notice__desc">
          后端仅提供商品列表与详情接口，新建 / 编辑 / 上下架 / 索引同步尚未开放；
          原型中的可编辑表单已改为只读展示。
        </div>
      </div>
    </div>

    <div v-loading="loading" class="detail-body">
      <el-result
        v-if="notFound"
        icon="warning"
        title="商品不存在"
        :sub-title="errorMessage"
      >
        <template #extra>
          <button type="button" class="btn btn--primary" @click="goBack">返回列表</button>
        </template>
      </el-result>

      <div v-else-if="!product" class="detail-placeholder">
        <el-empty :description="errorMessage || '正在加载商品详情…'" />
        <button
          v-if="errorMessage && !loading"
          type="button"
          class="btn btn--ghost"
          @click="loadDetail"
        >
          重新加载
        </button>
      </div>

      <div v-else class="detail-grid">
        <!-- 左栏 -->
        <div>
          <section class="card panel">
            <h3 class="h3 section-title">基本信息（SPU）</h3>
            <el-descriptions :column="2" border>
              <el-descriptions-item label="商品编码">
                {{ product.productNo || '—' }}
              </el-descriptions-item>
              <el-descriptions-item label="标题">
                {{ product.title || '—' }}
              </el-descriptions-item>
              <el-descriptions-item label="副标题" :span="2">
                {{ product.subtitle || '—' }}
              </el-descriptions-item>
              <el-descriptions-item label="分类">
                {{ product.categoryName || '—' }}
              </el-descriptions-item>
              <el-descriptions-item label="品牌">
                {{ product.brand || '—' }}
              </el-descriptions-item>
              <el-descriptions-item label="服务承诺" :span="2">
                {{ product.servicePolicy || '—' }}
              </el-descriptions-item>
            </el-descriptions>

            <div class="block">
              <div class="block__label">卖点</div>
              <ul v-if="sellingPoints.length > 0" class="point-list">
                <li v-for="(point, index) in sellingPoints" :key="index">{{ point }}</li>
              </ul>
              <p v-else class="caption">—</p>
            </div>

            <div class="block">
              <!--
                该字段对应后端 `detail_html`（mediumtext，富文本 HTML）。
                这里**按源码原样展示**而非渲染：既能看到真实存储内容，也避免在管理端引入 v-html 的 XSS 面。
              -->
              <div class="block__label">商品描述（后端字段为富文本 HTML，此处展示源码）</div>
              <pre class="text-block text-block--code">{{ product.description || '—' }}</pre>
            </div>

            <!-- 后端 usageSummary 目前恒为空字符串，为空时不渲染该区块 -->
            <div v-if="product.usageSummary" class="block">
              <div class="block__label">使用说明</div>
              <p class="text-block">{{ product.usageSummary }}</p>
            </div>
          </section>

          <section class="card panel">
            <h3 class="h3 section-title">规格与 SKU</h3>

            <div v-if="product.specAxes.length > 0" class="spec-axes">
              <div
                v-for="axis in product.specAxes"
                :key="axis.name"
                class="chips spec-chips"
              >
                <span class="caption spec-chips__label">{{ axis.name }}：</span>
                <span v-for="value in axis.values" :key="value" class="chip">{{ value }}</span>
              </div>
            </div>
            <p v-else class="caption">该商品未定义规格轴</p>

            <el-table :data="product.skus" row-key="id" style="width: 100%; margin-top: 14px">
              <el-table-column prop="code" label="SKU 编码" min-width="150" show-overflow-tooltip />
              <el-table-column label="规格" min-width="170">
                <template #default="{ row }">{{ specsText(asSku(row)) }}</template>
              </el-table-column>
              <el-table-column label="价格" width="110" align="right">
                <template #default="{ row }">{{ row.price ? `¥${row.price}` : '—' }}</template>
              </el-table-column>
              <el-table-column label="市场价" width="110" align="right">
                <template #default="{ row }">
                  {{ row.marketPrice ? `¥${row.marketPrice}` : '—' }}
                </template>
              </el-table-column>
              <el-table-column label="重量(g)" width="100" align="right">
                <template #default="{ row }">{{ row.weightGrams }}</template>
              </el-table-column>
              <!-- 后端给的是 stockHint（提示值），如实按「库存提示」展示，不当作真实库存 -->
              <el-table-column label="库存提示" width="110" align="right">
                <template #default="{ row }">{{ row.stockHint }}</template>
              </el-table-column>
              <el-table-column label="状态" width="100" align="center">
                <template #default="{ row }">
                  <span class="tag" :class="row.onSale ? 'tag--green' : 'tag--gray'">
                    {{ row.onSale ? '可售' : '不可售' }}
                  </span>
                </template>
              </el-table-column>
              <el-table-column label="条码" min-width="140" show-overflow-tooltip>
                <template #default="{ row }">{{ row.barcode || '—' }}</template>
              </el-table-column>

              <template #empty>
                <el-empty description="该商品暂无 SKU" />
              </template>
            </el-table>
          </section>
        </div>

        <!-- 右栏 -->
        <div>
          <section class="card panel media-panel">
            <h3 class="h3 section-title">媒体（{{ product.media.length }}）</h3>
            <div v-if="product.media.length > 0" class="media-grid">
              <figure
                v-for="item in product.media"
                :key="item.fileId || item.url"
                class="media-tile"
              >
                <span class="media-tile__frame" :class="{ 'media-tile__frame--main': item.main }">
                  <AuthedImage :file-id="item.fileId" :src="item.url" :alt="item.altText" />
                </span>
                <figcaption class="caption media-tile__caption">
                  {{ item.altText || (item.main ? '主图' : '—') }}
                </figcaption>
              </figure>
            </div>
            <el-empty v-else description="暂无媒体" />
          </section>

          <section class="card panel">
            <h3 class="h3 section-title">版本与索引</h3>
            <!-- 用原型 .amount-row 形态（左标签 / 右取值）承载，比为 4 条记录套 .timeline 更贴合真实数据 -->
            <div class="amount-row">
              <span>MySQL 版本</span>
              <span>{{ product.mysqlVersion }}</span>
            </div>
            <div class="amount-row">
              <span>ES 版本</span>
              <!-- 只有版本号这一个依据，不断言「已同步」 -->
              <span>{{ product.esVersion > 0 ? `v${product.esVersion}` : '未索引' }}</span>
            </div>
            <div class="amount-row">
              <span>发布时间</span>
              <span>{{ product.publishedAt ? formatDateTime(product.publishedAt) : '未发布' }}</span>
            </div>
            <div class="amount-row">
              <span>更新时间</span>
              <span>{{ formatDateTime(product.updatedAt) }}</span>
            </div>
          </section>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
/* loading 遮罩需要有高度，否则首屏加载时看不到 */
.detail-body {
  min-height: 240px;
}

.detail-placeholder {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 12px;
  padding: 24px 0 32px;
}

/* 原型 product-edit.html 的两栏：1fr / 380px；窄屏并为一栏 */
.detail-grid {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 380px;
  gap: 22px;
  align-items: start;
}

@media (max-width: 1080px) {
  .detail-grid {
    grid-template-columns: minmax(0, 1fr);
  }
}

/* 卡片内小标题：抵消 .panel 已有内边距，保持与其它卡片一致 */
.section-title {
  margin-bottom: 14px;
}

/* 只读字段块（卖点 / 描述） */
.block {
  margin-top: 18px;
}

.block__label {
  margin-bottom: 7px;
  font-size: var(--fs-small);
  font-weight: 700;
  color: var(--muted);
}

.point-list {
  margin: 0;
  padding-left: 18px;
  font-size: var(--fs-small);
  line-height: 1.7;
}

  .text-block {
    font-size: var(--fs-small);
    line-height: 1.7;
    color: var(--ink-2);
    white-space: pre-wrap;
  }

  /* 富文本源码（`detail_html`）：等宽、浅底、可换行，明确区别于普通正文 */
  .text-block--code {
    margin: 0;
    padding: 12px 14px;
    font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
    font-size: 12px;
    line-height: 1.6;
    color: var(--ink);
    background: var(--primary-softer);
    border: 1px solid var(--line);
    border-radius: var(--r-sm);
    white-space: pre-wrap;
    word-break: break-word;
  }

/* 规格轴：一行一条轴，用原型的 .chips 形态 */
.spec-chips {
  align-items: center;
  gap: 8px;
  margin-bottom: 8px;
}

.spec-chips:last-child {
  margin-bottom: 0;
}

.spec-chips__label {
  flex: 0 0 auto;
}

/* 规格 chip 仅为展示，去掉 .chip 的指针与悬浮反馈，避免看起来可点 */
.spec-chips .chip {
  display: inline-flex;
  align-items: center;
  cursor: default;
}

.spec-chips .chip:hover {
  color: var(--ink);
  background: var(--primary-softer);
}

/* 媒体网格：原型 repeat(3, 1fr) + gap 10px */
.media-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 10px;
}

.media-tile {
  margin: 0;
}

.media-tile__frame {
  display: block;
  aspect-ratio: 1;
  overflow: hidden;
  border: 2px solid transparent;
  border-radius: var(--r-sm);
}

/* 主图高亮：原型 border:2px solid var(--primary) */
.media-tile__frame--main {
  border-color: var(--primary);
}

.media-tile__caption {
  margin-top: 4px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

@media (max-width: 640px) {
  .media-grid {
    grid-template-columns: repeat(2, 1fr);
  }
}
</style>
