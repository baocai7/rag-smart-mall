<script setup lang="ts">
/** 商品草稿演示编辑器；当前保存/上下架只修改本地管理库，图片仅添加 URL，不上传二进制。 */
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { onBeforeRouteLeave, useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import AdminPageHeader from '@/components/admin/AdminPageHeader.vue'
import PageLoading from '@/components/common/PageLoading.vue'
import ErrorState from '@/components/common/ErrorState.vue'
import {
  createAdminProduct,
  getAdminProduct,
  listBrands,
  listCategories,
  saveAdminProduct,
  transitionProduct,
} from '@/api/admin-catalog'
import type { AdminBrand, AdminCategory, AdminProductDetail, AdminSkuDraft } from '@/types/admin-catalog'
import { PRODUCT_STATUS_LABEL } from '@/types/admin-catalog'

const route = useRoute()
const router = useRouter()

const loading = ref(true)
const saving = ref(false)
const notFound = ref(false)
const dirty = ref(false)
const tab = ref('basic')
const brands = ref<AdminBrand[]>([])
const categories = ref<AdminCategory[]>([])
const form = ref<AdminProductDetail | null>(null)
const snapshot = ref('')

const isNew = computed(() => route.params.id === 'new')
const pageTitle = computed(() => (isNew.value ? '新建商品' : '编辑商品'))

const mediaDraft = reactive({ url: '' })

/** 把当前表单序列化后与最近成功读取/保存的快照比较，供离开提醒使用。 */
function markDirty() {
  if (!form.value) return
  dirty.value = JSON.stringify(form.value) !== snapshot.value
}

watch(form, markDirty, { deep: true })

/** 加载品牌/分类后读取详情；new 路由会立即创建本地草稿并替换 URL，不等用户点击保存。 */
async function load() {
  loading.value = true
  notFound.value = false
  try {
    ;[brands.value, categories.value] = await Promise.all([listBrands(), listCategories()])
    if (isNew.value) {
      form.value = await createAdminProduct()
      await router.replace(`/admin/catalog/products/${form.value.id}/edit`)
    } else {
      form.value = await getAdminProduct(String(route.params.id))
    }
    snapshot.value = JSON.stringify(form.value)
    dirty.value = false
  } catch {
    notFound.value = true
    form.value = null
  } finally {
    loading.value = false
  }
}

function addPoint() {
  if (!form.value) return
  form.value.sellingPoints.push('')
}

function removePoint(i: number) {
  if (!form.value) return
  form.value.sellingPoints.splice(i, 1)
}

function addSku() {
  if (!form.value) return
  const axis = form.value.specAxes[0]
  const sku: AdminSkuDraft = {
    id: `sku-${Date.now().toString(36)}`,
    code: `${form.value.id.toUpperCase()}-${form.value.skus.length + 1}`,
    specs: axis ? { [axis.name]: axis.values[0] || '默认' } : { 规格: '默认' },
    price: '0.00',
    stockHint: 0,
    onSale: true,
  }
  form.value.skus.push(sku)
}

function removeSku(i: number) {
  if (!form.value) return
  form.value.skus.splice(i, 1)
}

function addImage() {
  if (!form.value || !mediaDraft.url.trim()) return
  form.value.images.push(mediaDraft.url.trim())
  if (!form.value.cover) form.value.cover = mediaDraft.url.trim()
  mediaDraft.url = ''
}

function removeImage(i: number) {
  if (!form.value) return
  const [removed] = form.value.images.splice(i, 1)
  if (form.value.cover === removed) form.value.cover = form.value.images[0] || ''
}

function setCover(url: string) {
  if (!form.value) return
  form.value.cover = url
}

/** 成功保存后使用返回对象重建快照；失败保留当前编辑内容并显示错误。 */
async function persist(submitReview = false) {
  if (!form.value) return
  saving.value = true
  try {
    form.value = await saveAdminProduct(form.value, { submitReview })
    snapshot.value = JSON.stringify(form.value)
    dirty.value = false
    ElMessage.success(submitReview ? '已保存并提交审核' : '草稿已保存')
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '保存失败')
  } finally {
    saving.value = false
  }
}

/** 有未保存内容时先保存，再调用上架并重新读取；多个调用之间没有页面级事务回滚。 */
async function publish() {
  if (!form.value) return
  saving.value = true
  try {
    if (dirty.value) {
      form.value = await saveAdminProduct(form.value)
    }
    await transitionProduct(form.value.id, 'publish')
    form.value = await getAdminProduct(form.value.id)
    snapshot.value = JSON.stringify(form.value)
    dirty.value = false
    ElMessage.success('已上架')
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '上架失败')
  } finally {
    saving.value = false
  }
}

/** 仅在表单与快照不同的情况下询问是否离开；取消时阻止路由跳转。 */
onBeforeRouteLeave(async () => {
  if (!dirty.value) return true
  try {
    await ElMessageBox.confirm('有未保存的修改，确定离开吗？', '离开确认', { type: 'warning' })
    return true
  } catch {
    return false
  }
})

onMounted(load)
watch(
  () => route.params.id,
  (id, prev) => {
    if (id && id !== prev && id !== 'new') {
      // avoid reload loop after create→replace
      if (!form.value || form.value.id !== id) load()
    }
  },
)
</script>

<template>
  <div class="page">
    <AdminPageHeader
      page-id="B04"
      :title="pageTitle"
      description="保存草稿会提升 MySQL 版本；无标题/分类不可保存，无可用 SKU 不可上架。详情使用纯文本（演示环境未接入富文本编辑器）。"
    >
      <template #actions>
        <el-button @click="router.push('/admin/catalog/products')">返回列表</el-button>
        <el-button :loading="saving" :disabled="!form" @click="persist(false)">保存草稿</el-button>
        <el-button
          class="btn-brand"
          :loading="saving"
          :disabled="!form"
          @click="persist(true)"
        >
          提交审核
        </el-button>
        <el-button
          v-if="form && (form.status === 'PENDING_REVIEW' || form.status === 'OFF_SALE')"
          class="btn-action"
          :loading="saving"
          @click="publish"
        >
          上架
        </el-button>
      </template>
    </AdminPageHeader>

    <PageLoading v-if="loading" text="加载商品…" />
    <ErrorState
      v-else-if="notFound"
      title="商品不存在"
      description="请从商品列表重新进入。"
      retry-text="返回列表"
      @retry="router.push('/admin/catalog/products')"
    />

    <template v-else-if="form">
      <div class="meta">
        <span class="mono">{{ form.id }}</span>
        <span class="status-tag status-tag--info">{{ PRODUCT_STATUS_LABEL[form.status] }}</span>
        <span class="typo-caption">
          MySQL v{{ form.mysqlVersion }} / ES v{{ form.esVersion }}
          <template v-if="dirty"> · 未保存</template>
        </span>
      </div>

      <el-tabs v-model="tab" class="tabs">
        <el-tab-pane label="基础信息" name="basic">
          <div class="panel form-grid">
            <el-form label-position="top">
              <el-form-item label="标题" required>
                <el-input v-model="form.title" maxlength="80" show-word-limit />
              </el-form-item>
              <div class="row2">
                <el-form-item label="品牌" required>
                  <el-select v-model="form.brand" filterable allow-create style="width: 100%">
                    <el-option v-for="b in brands" :key="b.id" :label="b.name" :value="b.name" />
                  </el-select>
                </el-form-item>
                <el-form-item label="分类" required>
                  <el-select v-model="form.categoryId" style="width: 100%">
                    <el-option
                      v-for="c in categories"
                      :key="c.id"
                      :label="c.name"
                      :value="c.id"
                    />
                  </el-select>
                </el-form-item>
              </div>
              <el-form-item label="卖点">
                <div v-for="(_, i) in form.sellingPoints" :key="i" class="point-row">
                  <el-input v-model="form.sellingPoints[i]" placeholder="卖点文案" />
                  <el-button text type="danger" @click="removePoint(i)">删除</el-button>
                </div>
                <el-button text type="primary" @click="addPoint">添加卖点</el-button>
              </el-form-item>
              <el-form-item label="详情描述">
                <el-input
                  v-model="form.description"
                  type="textarea"
                  :autosize="{ minRows: 5, maxRows: 12 }"
                  maxlength="4000"
                  show-word-limit
                />
              </el-form-item>
              <el-form-item label="使用摘要">
                <el-input v-model="form.usageSummary" type="textarea" :autosize="{ minRows: 2, maxRows: 6 }" />
              </el-form-item>
            </el-form>
          </div>
        </el-tab-pane>

        <el-tab-pane label="SKU" name="sku">
          <div class="panel">
            <div class="sku-toolbar">
              <p class="typo-caption">规格组合去重；价格为字符串金额，不在前端做成交计算。</p>
              <el-button class="btn-brand" @click="addSku">新增 SKU</el-button>
            </div>
            <el-table :data="form.skus">
              <el-table-column label="编码" min-width="140">
                <template #default="{ row }">
                  <el-input v-model="row.code" />
                </template>
              </el-table-column>
              <el-table-column label="规格" min-width="160">
                <template #default="{ row }">
                  <el-input
                    :model-value="Object.entries(row.specs).map(([k, v]) => `${k}:${v}`).join(' / ')"
                    @update:model-value="
                      (val: string) => {
                        const specs: Record<string, string> = {}
                        val.split('/').forEach((part) => {
                          const [k, ...rest] = part.split(':')
                          if (k?.trim()) specs[k.trim()] = rest.join(':').trim() || '默认'
                        })
                        row.specs = Object.keys(specs).length ? specs : { 规格: '默认' }
                      }
                    "
                  />
                </template>
              </el-table-column>
              <el-table-column label="展示价" width="120">
                <template #default="{ row }">
                  <el-input v-model="row.price" />
                </template>
              </el-table-column>
              <el-table-column label="库存提示" width="110">
                <template #default="{ row }">
                  <el-input-number v-model="row.stockHint" :min="0" :max="99999" controls-position="right" />
                </template>
              </el-table-column>
              <el-table-column label="可售" width="80">
                <template #default="{ row }">
                  <el-switch v-model="row.onSale" />
                </template>
              </el-table-column>
              <el-table-column label="操作" width="90">
                <template #default="{ $index }">
                  <el-button text type="danger" @click="removeSku($index)">删除</el-button>
                </template>
              </el-table-column>
            </el-table>
          </div>
        </el-tab-pane>

        <el-tab-pane label="媒体" name="media">
          <div class="panel">
            <div class="media-add">
              <el-input v-model="mediaDraft.url" placeholder="图片 URL（演示用外链）" />
              <el-button class="btn-brand" @click="addImage">添加</el-button>
            </div>
            <div v-if="form.images.length" class="media-grid">
              <figure v-for="(url, i) in form.images" :key="url + i">
                <img :src="url" alt="" />
                <figcaption>
                  <el-button
                    text
                    type="primary"
                    :disabled="form.cover === url"
                    @click="setCover(url)"
                  >
                    {{ form.cover === url ? '封面' : '设为封面' }}
                  </el-button>
                  <el-button text type="danger" @click="removeImage(i)">删除</el-button>
                </figcaption>
              </figure>
            </div>
            <p v-else class="typo-caption empty">暂无图片。真实环境将走签名上传至 MinIO。</p>
          </div>
        </el-tab-pane>

        <el-tab-pane label="知识附件" name="knowledge">
          <div class="panel knowledge">
            <p class="typo-caption">
              知识来源上传与分块预览在 B06/B07。可将当前商品 ID 带入知识列表筛选。
            </p>
            <el-button
              class="btn-brand"
              @click="router.push({ path: '/admin/knowledge/sources', query: { productId: form.id } })"
            >
              前往知识列表
            </el-button>
          </div>
        </el-tab-pane>
      </el-tabs>
    </template>
  </div>
</template>

<style scoped>
.meta {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
  margin-bottom: 14px;
}

.mono {
  font-family: var(--font-mono);
  font-size: 12px;
  color: var(--ink-secondary);
}

.panel {
  background: var(--bg-surface);
  border: 1px solid var(--border);
  border-radius: 10px;
  padding: 16px;
}

.form-grid {
  max-width: 860px;
}

.row2 {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
}

.point-row {
  display: flex;
  gap: 8px;
  margin-bottom: 8px;
}

.sku-toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
  margin-bottom: 12px;
}

.media-add {
  display: flex;
  gap: 8px;
  margin-bottom: 16px;
}

.media-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(140px, 1fr));
  gap: 12px;
}

.media-grid figure {
  margin: 0;
  border: 1px solid var(--border);
  border-radius: 8px;
  overflow: hidden;
  background: var(--bg-muted);
}

.media-grid img {
  width: 100%;
  aspect-ratio: 1;
  object-fit: cover;
}

.media-grid figcaption {
  display: flex;
  justify-content: space-between;
  padding: 4px 6px;
}

.empty,
.knowledge p {
  margin: 0 0 12px;
}

@media (max-width: 720px) {
  .row2 {
    grid-template-columns: 1fr;
  }
}
</style>
