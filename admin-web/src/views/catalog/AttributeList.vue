<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { adminAttributeApi } from '@/api/admin-attribute'
import type { AdminAttributeResponse, CategoryAttributeResponse } from '@/api/admin-attribute'
import { adminCategoryApi } from '@/api/admin-category'
import type { AdminCategoryResponse } from '@/api/admin-category'
import { resolveApiErrorMessage } from '@/api/error-messages'
import { ElMessage } from 'element-plus'

/**
 * 属性管理（只读）。
 *
 * 后端目前**只开放两个 GET**（全局属性字典 / 分类属性模板），
 * 没有新增 / 编辑 / 删除接口，故本页不放置任何写操作按钮。
 */

/**
 * `value_type` 的中文映射 —— 唯一口径。
 *
 * 后端建表 SQL 的 CHECK 约束只有这 4 个取值；未知值**原样回显**，便于联调排查。
 */
const VALUE_TYPE_LABELS: Readonly<Record<string, string>> = {
  TEXT: '文本',
  NUMBER: '数值',
  BOOLEAN: '布尔',
  OPTION: '枚举',
}

function valueTypeLabel(valueType: string): string {
  return VALUE_TYPE_LABELS[valueType] ?? valueType
}

/**
 * 归一化 `optionJson`。
 *
 * ⚠️ 后端该字段带 `@JsonRawValue`，正常情况前端收到的**已是数组**，切勿 `JSON.parse`。
 * 这里仅做安全兜底：数组直接用；字符串容错尝试解析；其他一律忽略。
 */
function normalizeOptionJson(optionJson: unknown): string[] {
  const toStrings = (items: unknown[]): string[] =>
    items.map((item) => (typeof item === 'string' ? item : String(item)))

  if (Array.isArray(optionJson)) return toStrings(optionJson)

  if (typeof optionJson === 'string') {
    try {
      const parsed: unknown = JSON.parse(optionJson)
      return Array.isArray(parsed) ? toStrings(parsed) : []
    } catch {
      return []
    }
  }

  return []
}

/** 选项列取值：非 `OPTION` 类型不渲染选项 */
function optionsOf(row: AdminAttributeResponse): string[] {
  if (row.valueType !== 'OPTION') return []
  return normalizeOptionJson(row.optionJson)
}

/**
 * el-table 插槽的 `row` 被 Element Plus 标注为宽泛的 `DefaultRow`，
 * 这里统一收窄回具体响应类型，避免模板里重复写类型断言。
 */
function asAttribute(row: unknown): AdminAttributeResponse {
  return row as AdminAttributeResponse
}

/** 统一的错误提示：经 `error-messages` 映射后端错误码为中文，未命中回退后端原文 */
function notifyError(error: unknown, fallback: string): void {
  ElMessage.error(resolveApiErrorMessage(error, fallback))
}

// —— 区块一：全局属性字典 ——
const dictLoading = ref(false)
const attributes = ref<AdminAttributeResponse[]>([])

// —— 区块二：分类属性模板 ——
const categoryLoading = ref(false)
const categories = ref<AdminCategoryResponse[]>([])
const selectedCategoryId = ref<string | null>(null)
const templateLoading = ref(false)
const categoryAttributes = ref<CategoryAttributeResponse[]>([])

/** 加载全局属性字典；失败只提示，不抛给调用方，避免炸页面 */
async function loadAttributes(): Promise<void> {
  dictLoading.value = true
  try {
    attributes.value = await adminAttributeApi.listAttributes()
  } catch (error) {
    console.error('[catalog] 加载属性字典失败：', error)
    notifyError(error, '加载属性字典失败')
  } finally {
    dictLoading.value = false
  }
}

/** 加载分类下拉选项 */
async function loadCategories(): Promise<void> {
  categoryLoading.value = true
  try {
    categories.value = await adminCategoryApi.listCategories()
  } catch (error) {
    console.error('[catalog] 加载分类列表失败：', error)
    notifyError(error, '加载分类列表失败')
  } finally {
    categoryLoading.value = false
  }
}

/** 加载所选分类的属性模板 */
async function loadCategoryAttributes(): Promise<void> {
  if (!selectedCategoryId.value) {
    categoryAttributes.value = []
    return
  }

  templateLoading.value = true
  try {
    categoryAttributes.value = await adminAttributeApi.listCategoryAttributes(
      selectedCategoryId.value,
    )
  } catch (error) {
    console.error('[catalog] 加载分类属性模板失败：', error)
    notifyError(error, '加载分类属性模板失败')
    categoryAttributes.value = []
  } finally {
    templateLoading.value = false
  }
}

/** 切换分类：清空旧数据后重新拉取，避免展示上一个分类的残留 */
function handleCategoryChange(): void {
  categoryAttributes.value = []
  void loadCategoryAttributes()
}

onMounted(() => {
  void loadAttributes()
  void loadCategories()
})
</script>

<template>
  <div class="admin-page">
    <div class="admin-top">
      <div>
        <span class="micro">商品与目录</span>
        <h1 class="h1">属性管理</h1>
        <p class="caption">查看全局属性字典与各分类的属性模板，值类型决定商品侧的录入方式。</p>
      </div>
    </div>

    <div class="notice notice--info">
      <div class="notice__body">
        <div class="notice__title">属性目前仅支持查看</div>
        <div class="notice__desc">后端只开放了列表接口，新增 / 编辑 / 删除尚未提供。</div>
      </div>
    </div>

    <!-- 区块一：全局属性字典 -->
    <div class="card table-card">
      <div class="section__head section__head--card">
        <div>
          <h2 class="h2">属性字典</h2>
          <p class="caption">全平台共用的属性定义，供各分类的属性模板引用。</p>
        </div>
      </div>

      <el-table v-loading="dictLoading" :data="attributes" row-key="id" style="width: 100%">
        <el-table-column prop="code" label="属性编码" min-width="160" show-overflow-tooltip />
        <el-table-column prop="name" label="属性名称" min-width="150" show-overflow-tooltip />
        <el-table-column label="值类型" width="110" align="center">
          <template #default="{ row }">
            <el-tag type="info" effect="plain">{{ valueTypeLabel(row.valueType) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="单位" width="100" align="center">
          <template #default="{ row }">
            <span>{{ row.unit || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="选项" min-width="240">
          <template #default="{ row }">
            <template v-if="optionsOf(asAttribute(row)).length > 0">
              <el-tag
                v-for="option in optionsOf(asAttribute(row))"
                :key="option"
                class="option-tag"
                type="info"
                effect="plain"
              >
                {{ option }}
              </el-tag>
            </template>
            <span v-else>—</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="100" align="center">
          <template #default="{ row }">
            <el-tag :type="row.enabled ? 'success' : 'info'">
              {{ row.enabled ? '启用' : '停用' }}
            </el-tag>
          </template>
        </el-table-column>

        <template #empty>
          <el-empty description="暂无属性数据" />
        </template>
      </el-table>
    </div>

    <!-- 区块二：分类属性模板 -->
    <div class="card table-card">
      <div class="section__head section__head--card">
        <div>
          <h2 class="h2">分类属性模板</h2>
          <p class="caption">选择分类后查看该分类下挂载的属性，以及是否必填、是否影响 SKU。</p>
        </div>
        <el-select
          v-model="selectedCategoryId"
          v-loading="categoryLoading"
          class="category-select"
          placeholder="请选择分类"
          clearable
          filterable
          @change="handleCategoryChange"
        >
          <el-option
            v-for="category in categories"
            :key="category.id"
            :label="category.name"
            :value="category.id"
          />
        </el-select>
      </div>

      <el-table
        v-if="selectedCategoryId"
        v-loading="templateLoading"
        :data="categoryAttributes"
        row-key="attributeId"
        style="width: 100%"
      >
        <el-table-column prop="code" label="属性编码" min-width="160" show-overflow-tooltip />
        <el-table-column prop="name" label="名称" min-width="150" show-overflow-tooltip />
        <el-table-column label="值类型" width="110" align="center">
          <template #default="{ row }">
            <el-tag type="info" effect="plain">{{ valueTypeLabel(row.valueType) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="单位" width="100" align="center">
          <template #default="{ row }">
            <span>{{ row.unit || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="必填" width="90" align="center">
          <template #default="{ row }">
            <el-tag :type="row.required ? 'danger' : 'info'" effect="plain">
              {{ row.required ? '必填' : '非必填' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="影响 SKU" width="110" align="center">
          <template #default="{ row }">
            <el-tag :type="row.sku ? 'success' : 'info'" effect="plain">
              {{ row.sku ? '是' : '否' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="sortOrder" label="排序" width="90" align="center" />

        <template #empty>
          <el-empty description="该分类暂未配置属性模板" />
        </template>
      </el-table>

      <div v-else class="template-placeholder">
        <el-empty description="请选择分类以查看其属性模板" />
      </div>
    </div>
  </div>
</template>

<style scoped>
/* 卡片内的区块标题：抵消 .section__head 默认的下边距，改由表格自带间距承接 */
.section__head--card {
  margin-bottom: 0;
  padding: 20px 20px 16px;
}

.category-select {
  flex: 0 0 auto;
  width: 220px;
}

/* 选项标签之间留出间距 */
.option-tag {
  margin: 2px 6px 2px 0;
}

.template-placeholder {
  padding: 24px 0 32px;
}
</style>
