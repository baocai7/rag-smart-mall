<script setup lang="ts">
import '@/styles/functional-pages.scss'
import { computed, nextTick, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import AuthedImage from '@/components/AuthedImage/index.vue'
import adminProductApi, {
  isProductEditable,
  mediaTypeFromContentType,
  mediaTypeLabel,
  PRODUCT_MEDIA_TYPES,
  productStatusLabel,
} from '@/api/admin-product'
import type {
  AdminProductDetailResponse,
  AdminProductMedia,
  CreateProductMediaPayload,
  ProductMediaUploadResponse,
  ReplaceProductMediaPayload,
} from '@/api/admin-product'
import adminFileApi, { PRODUCT_MEDIA_UPLOAD } from '@/api/admin-file'
import { resolveApiErrorMessage } from '@/api/error-messages'

/**
 * 媒体管理面板（可写版）。
 *
 * 本组件取代了 `ProductDetail.vue` 里原先那份**只读**的「媒体」区块，
 * 接上后端的媒体写接口（上传 / 关联新增 / 整体替换 / 删除）。
 *
 * 关键契约（逐条对照后端 `ProductMediaUploadService` / `ProductMediaWriteService`）：
 * - 写操作只允许 `DRAFT` / `OFF_SALE` 状态的商品（`Media changes require a DRAFT or
 *   OFF_SALE product.`），故非该状态时全部按钮 `disabled` + tooltip；
 * - 「上传」与「关联」是**两步**：先 `POST /admin/files/product-media` 拿到 `fileId`
 *   （须为 `ACTIVE`），再由用户确认类型 / 主图 / 排序 / 替代文字后 `POST …/media` 关联。
 *   上传成功但取消关联时，文件已经存在于对象存储，**必须如实提示用户**；
 * - `mediaType` 必须与文件的 content type 匹配，否则后端报
 *   `mediaType does not match the file content type.`；
 * - 只有 `IMAGE` 能设为主图，且设为主图会**自动清掉原主图**（不报错）；
 * - 媒体项**不可换文件**（替换接口的路径里就是 `fileId`），只能改类型 / 主图 / 排序 / 替代文字；
 * - 写操作成功后端返回**整个商品详情**，本组件据此 `emit('updated', detail)`；
 *   删除返回 204 无响应体，本组件重新拉一次详情再 emit。
 */

interface Props {
  productId: string
  /** 商品状态；非 DRAFT / OFF_SALE 时全部写操作禁用 */
  productStatus: string
  /** 商品当前的乐观锁版本（详情里的 mysqlVersion）；写操作都要带 */
  productVersion: number
  media: AdminProductMedia[]
}

const props = defineProps<Props>()

const emit = defineEmits<{ (e: 'updated', detail: AdminProductDetailResponse): void }>()

/** 「只有草稿 / 已下架可改媒体」的说明文案（后端原文的中文） */
const EDIT_LOCKED_TIP = '只有「草稿」或「已下架」状态的商品才能增删改媒体'

const editable = computed(() => isProductEditable(props.productStatus))

/** 商品当前是否已有主图 —— 决定上传后是否默认勾选「设为主图」 */
const hasMainImage = computed(() => props.media.some((item) => item.main === true))

// —————————————— 通用工具 ——————————————

/** 字节数 → 可读文本（仅用于提示，不参与判定） */
function formatBytes(bytes: number): string {
  if (bytes >= 1024 * 1024) return `${(bytes / (1024 * 1024)).toFixed(1)} MiB`
  if (bytes >= 1024) return `${(bytes / 1024).toFixed(1)} KiB`
  return `${bytes} B`
}

/** 扩展名白名单（`readonly string[]` 便于 `includes(string)`） */
const ALLOWED_EXTENSIONS: readonly string[] = PRODUCT_MEDIA_UPLOAD.extensions

/** 取小写扩展名（无点号时返回空串） */
function fileExtension(name: string): string {
  const dot = name.lastIndexOf('.')
  return dot >= 0 ? name.slice(dot).toLowerCase() : ''
}

/**
 * 上传前置校验 —— 尽力对齐后端规则，减少必然失败的上传：
 * 1. 空文件拒绝；
 * 2. 大小 ≤ 10 MiB；
 * 3. 扩展名必须落在白名单内；
 * 4. 扩展名与浏览器声明的内容类型一致（图片 ↔ `image/*`、`.mp4` ↔ `video/*`、
 *    `.pdf` ↔ `application/pdf`）。后端还会校验文件头魔数，这一步只能校验前后端一致的部分。
 *
 * 返回中文错误提示；通过校验返回 `null`。
 */
function validateFile(file: File): string | null {
  if (file.size === 0) return '文件内容为空，请重新选择'

  if (file.size > PRODUCT_MEDIA_UPLOAD.maxBytes) {
    return `文件大小 ${formatBytes(file.size)} 超过上限 10 MiB`
  }

  const ext = fileExtension(file.name)
  if (!ALLOWED_EXTENSIONS.includes(ext)) {
    return `不支持的文件类型「${ext || file.name}」，仅支持 ${PRODUCT_MEDIA_UPLOAD.extensions.join(' / ')}`
  }

  const declared = (file.type || '').toLowerCase()
  // 浏览器未给出 MIME 时放行，交由后端按文件头魔数判定
  if (declared) {
    const matches =
      ext === '.pdf'
        ? declared === 'application/pdf'
        : ext === '.mp4'
          ? declared.startsWith('video/')
          : declared.startsWith('image/')
    if (!matches) {
      return `文件扩展名与内容类型不一致（${declared}），请重新选择`
    }
  }

  return null
}

/** 统一的错误提示：经 `error-messages` 映射后端错误码为中文，未命中回退后端原文 */
function notifyError(error: unknown, fallback: string): void {
  console.error('[catalog] 媒体操作失败：', error)
  ElMessage.error(resolveApiErrorMessage(error, fallback))
}

// —————————————— 上传（第一步：上传文件） ——————————————

const fileInputRef = ref<HTMLInputElement | null>(null)
const uploading = ref(false)

/** 由按钮触发隐藏的原生 file input（不走 el-upload，避免它自行发请求绕开 apiClient 鉴权） */
function triggerFilePick(): void {
  if (!editable.value || uploading.value) return
  fileInputRef.value?.click()
}

async function handleFilePicked(event: Event): Promise<void> {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0] ?? null
  // 立即清空，保证同一文件可被再次选择
  input.value = ''
  if (!file) return

  const invalid = validateFile(file)
  if (invalid) {
    ElMessage.error(invalid)
    return
  }

  uploading.value = true
  try {
    const resp = await adminFileApi.uploadProductMedia(file)
    if (resp.status !== 'ACTIVE') {
      // 未就绪的文件后端不允许关联，如实告知而不继续走对话框
      ElMessage.error(`文件未就绪（状态 ${resp.status}），无法关联到商品`)
      return
    }
    openLinkDialog(resp)
  } catch (error) {
    notifyError(error, '上传失败')
  } finally {
    uploading.value = false
  }
}

// —————————————— 关联对话框（第二步：确认后关联到商品） ——————————————

/** 关联 / 编辑两个对话框共用的表单形态 */
interface MediaForm {
  mediaType: string
  main: boolean
  sort: number
  altText: string
}

const mediaFormRules: FormRules<MediaForm> = {
  mediaType: [{ required: true, message: '请选择媒体类型', trigger: 'change' }],
  sort: [
    {
      validator: (_rule, value, callback) => {
        if (typeof value !== 'number' || !Number.isInteger(value) || value < 0) {
          callback(new Error('排序需为不小于 0 的整数'))
          return
        }
        callback()
      },
      trigger: 'change',
    },
  ],
  altText: [{ max: 255, message: '替代文字最多 255 个字符', trigger: 'blur' }],
}

const linkDialogVisible = ref(false)
const linkSubmitting = ref(false)
const linkFormRef = ref<FormInstance>()
const linkForm = reactive<MediaForm>({ mediaType: '', main: false, sort: 0, altText: '' })
/** 本次上传的文件（取消关联时用于如实提示） */
const pendingUpload = ref<ProductMediaUploadResponse | null>(null)
/** 由 content type 推断出的媒体类型；`null` 表示推断不出，需要用户从下拉手选 */
const inferredMediaType = ref<string | null>(null)

/** 上传文件摘要（对话框顶部展示，避免模板里对可空值做类型收窄） */
const pendingUploadBrief = computed(() => {
  const upload = pendingUpload.value
  if (!upload) return ''
  return `${upload.originalName}（${formatBytes(upload.sizeBytes)}，${upload.contentType}）`
})

/** 推断出的类型的中文标签（`null` 时为空串） */
const inferredMediaLabel = computed(() =>
  inferredMediaType.value ? mediaTypeLabel(inferredMediaType.value) : '',
)

// 类型不是 IMAGE 时强制关闭主图开关，避免提交一个后端必然拒绝的组合
watch(
  () => linkForm.mediaType,
  (type) => {
    if (type !== 'IMAGE') linkForm.main = false
  },
)

function openLinkDialog(upload: ProductMediaUploadResponse): void {
  const inferred = mediaTypeFromContentType(upload.contentType)
  pendingUpload.value = upload
  inferredMediaType.value = inferred
  linkForm.mediaType = inferred ?? ''
  // ⚠️ 默认值：商品当前没有主图时默认勾选「设为主图」；但只有 IMAGE 才允许勾选
  linkForm.main = inferred === 'IMAGE' && !hasMainImage.value
  linkForm.sort = props.media.length
  linkForm.altText = ''
  linkDialogVisible.value = true
  void nextTick(() => linkFormRef.value?.clearValidate())
}

/** 取消关联：文件已落对象存储但**未关联**，如实提示，不假装什么都没发生 */
function handleLinkCancel(): void {
  const upload = pendingUpload.value
  linkDialogVisible.value = false
  pendingUpload.value = null
  if (upload) {
    void ElMessageBox.alert(
      `文件「${upload.originalName}」已上传到对象存储，但未关联到本商品，列表中不会出现。` +
        '如需使用，请重新上传并在确认框中完成关联。',
      '文件已上传，未关联',
      { confirmButtonText: '知道了', type: 'warning' },
    ).catch(() => undefined)
  }
}

async function handleLinkSubmit(): Promise<void> {
  if (!linkFormRef.value) return
  const upload = pendingUpload.value
  if (!upload) return

  const valid = await linkFormRef.value.validate().catch(() => false)
  if (!valid) return

  linkSubmitting.value = true
  try {
    const altText = linkForm.altText.trim()
    const payload: CreateProductMediaPayload = {
      fileId: upload.fileId,
      mediaType: linkForm.mediaType,
      // 非 IMAGE 一律不允许为主图，这里再兜一层
      main: linkForm.mediaType === 'IMAGE' ? linkForm.main : false,
      sort: linkForm.sort,
      altText: altText ? altText : null,
      productVersion: props.productVersion,
    }
    const detail = await adminProductApi.createProductMedia(props.productId, payload)
    ElMessage.success('媒体已关联到商品')
    // 先清空再关闭，避免关闭回调把成功误判成「未关联」
    pendingUpload.value = null
    linkDialogVisible.value = false
    emit('updated', detail)
  } catch (error) {
    notifyError(error, '关联媒体失败')
  } finally {
    linkSubmitting.value = false
  }
}

// —————————————— 编辑对话框（文件不可替换） ——————————————

const editDialogVisible = ref(false)
const editSubmitting = ref(false)
const editFormRef = ref<FormInstance>()
const editForm = reactive<MediaForm>({ mediaType: '', main: false, sort: 0, altText: '' })
/** 正在编辑的媒体 fileId —— 替换接口的路径里就是它，故**文件本身不可更换** */
const editingFileId = ref('')
/** 行内操作进行中的 fileId（用于临时禁用该磁贴按钮） */
const busyFileId = ref<string | null>(null)

watch(
  () => editForm.mediaType,
  (type) => {
    if (type !== 'IMAGE') editForm.main = false
  },
)

function openEditDialog(item: AdminProductMedia): void {
  editingFileId.value = item.fileId
  editForm.mediaType = item.type
  editForm.main = item.main
  editForm.sort = item.sort
  editForm.altText = item.altText ?? ''
  editDialogVisible.value = true
  void nextTick(() => editFormRef.value?.clearValidate())
}

async function handleEditSubmit(): Promise<void> {
  if (!editFormRef.value) return
  if (!editingFileId.value) return

  const valid = await editFormRef.value.validate().catch(() => false)
  if (!valid) return

  editSubmitting.value = true
  try {
    const altText = editForm.altText.trim()
    const payload: ReplaceProductMediaPayload = {
      mediaType: editForm.mediaType,
      main: editForm.mediaType === 'IMAGE' ? editForm.main : false,
      sort: editForm.sort,
      altText: altText ? altText : null,
      productVersion: props.productVersion,
    }
    const detail = await adminProductApi.replaceProductMedia(
      props.productId,
      editingFileId.value,
      payload,
    )
    ElMessage.success('保存成功')
    editDialogVisible.value = false
    emit('updated', detail)
  } catch (error) {
    notifyError(error, '保存媒体失败')
  } finally {
    editSubmitting.value = false
  }
}

// —————————————— 行内操作：设为主图 / 删除 ——————————————

/** 设为主图：整行字段原样带上，只把 main 置 true；后端会自动清掉原主图（不报错） */
async function handleSetMain(item: AdminProductMedia): Promise<void> {
  busyFileId.value = item.fileId
  try {
    const payload: ReplaceProductMediaPayload = {
      mediaType: item.type,
      main: true,
      sort: item.sort,
      altText: item.altText ? item.altText : null,
      productVersion: props.productVersion,
    }
    const detail = await adminProductApi.replaceProductMedia(props.productId, item.fileId, payload)
    // 后端静默顶掉原主图，这里明确告知，避免用户以为出了错
    ElMessage.success('已设为主图，原主图已自动取消')
    emit('updated', detail)
  } catch (error) {
    notifyError(error, '设为主图失败')
  } finally {
    busyFileId.value = null
  }
}

/** 删除关联：二次确认说明「只解绑不删文件」；接口返回 204，故重新拉详情后 emit */
async function handleDelete(item: AdminProductMedia): Promise<void> {
  try {
    await ElMessageBox.confirm(
      `确定解除文件「${item.altText || item.fileId}」与本商品的关联吗？` +
        '此操作只解除与本商品的关联，不会删除文件本身。',
      '删除确认',
      { confirmButtonText: '确定', cancelButtonText: '取消', type: 'warning' },
    )
  } catch {
    // 用户取消
    return
  }

  busyFileId.value = item.fileId
  try {
    await adminProductApi.deleteProductMedia(props.productId, item.fileId, props.productVersion)
    ElMessage.success('已解除关联')
    try {
      const detail = await adminProductApi.getProductDetail(props.productId)
      emit('updated', detail)
    } catch (error) {
      console.error('[catalog] 删除媒体后刷新商品详情失败：', error)
      ElMessage.warning('媒体已解除关联，但刷新详情失败，请手动刷新页面')
    }
  } catch (error) {
    notifyError(error, '删除失败')
  } finally {
    busyFileId.value = null
  }
}
</script>

<template>
  <section data-functional-page="ProductMediaPanel" class="card panel media-panel">
    <div class="panel__head">
      <h3 class="h3">媒体（{{ props.media.length }}）</h3>
      <!-- 非 DRAFT / OFF_SALE 时禁用上传；disabled 按钮不派发事件，包一层 span 让 tooltip 生效 -->
      <el-tooltip :disabled="editable" :content="EDIT_LOCKED_TIP" placement="top">
        <span class="action-item">
          <button
            type="button"
            class="btn btn--primary btn--sm"
            :disabled="!editable || uploading"
            @click="triggerFilePick"
          >
            {{ uploading ? '上传中…' : '＋ 上传图片' }}
          </button>
        </span>
      </el-tooltip>
    </div>

    <p v-if="!editable" class="caption panel__note">
      当前商品状态为「{{ productStatusLabel(props.productStatus) }}」，{{ EDIT_LOCKED_TIP }}。
    </p>

    <!-- 上传由 adminFileApi 亲自发起（multipart + 鉴权 + Idempotency-Key），故用原生 input 触发 -->
    <input
      ref="fileInputRef"
      type="file"
      hidden
      :accept="PRODUCT_MEDIA_UPLOAD.accept"
      @change="handleFilePicked"
    />

    <div v-if="props.media.length > 0" class="media-grid">
      <figure
        v-for="item in props.media"
        :key="item.fileId || item.url"
        class="media-tile"
      >
        <span class="media-tile__frame" :class="{ 'media-tile__frame--main': item.main }">
          <AuthedImage :file-id="item.fileId" :src="item.url" :alt="item.altText" />
        </span>
        <!-- 图片是常态，不打类型标签以免噪音；视频 / 文档才提示类型 -->
        <div class="media-tile__meta">
          <span v-if="item.type !== 'IMAGE'" class="tag tag--gray">{{ mediaTypeLabel(item.type) }}</span>
          <span v-if="item.main" class="tag tag--green">主图</span>
        </div>
        <figcaption class="caption media-tile__caption">
          {{ item.altText || (item.main ? '主图' : '—') }}
        </figcaption>

        <div class="media-tile__actions">
          <!-- 业务规则：只有 IMAGE 能当主图，且已是主图时不显示该动作 -->
          <el-tooltip
            v-if="item.main !== true && item.type === 'IMAGE'"
            :disabled="editable"
            :content="EDIT_LOCKED_TIP"
            placement="top"
          >
            <span class="action-item">
              <button
                type="button"
                class="btn btn--text btn--sm"
                :disabled="!editable || busyFileId === item.fileId"
                @click="handleSetMain(item)"
              >
                设为主图
              </button>
            </span>
          </el-tooltip>
          <el-tooltip :disabled="editable" :content="EDIT_LOCKED_TIP" placement="top">
            <span class="action-item">
              <button
                type="button"
                class="btn btn--text btn--sm"
                :disabled="!editable || busyFileId === item.fileId"
                @click="openEditDialog(item)"
              >
                编辑
              </button>
            </span>
          </el-tooltip>
          <el-tooltip :disabled="editable" :content="EDIT_LOCKED_TIP" placement="top">
            <span class="action-item">
              <button
                type="button"
                class="btn btn--text btn--sm btn--danger-text"
                :disabled="!editable || busyFileId === item.fileId"
                @click="handleDelete(item)"
              >
                删除
              </button>
            </span>
          </el-tooltip>
        </div>
      </figure>
    </div>
    <el-empty v-else description="暂无媒体" />

    <!-- 第二步：上传成功后确认关联（刻意与上传分开） -->
    <el-dialog data-functional-overlay="ProductMediaPanel"
      v-model="linkDialogVisible"
      title="关联已上传文件"
      width="560px"
      :close-on-click-modal="false"
      :close-on-press-escape="false"
      :show-close="false"
      destroy-on-close
    >
      <div v-if="pendingUploadBrief" class="notice notice--info form-notice">
        <div class="notice__body">
          <div class="notice__title">文件已上传，待确认关联</div>
          <div class="notice__desc">{{ pendingUploadBrief }}</div>
        </div>
      </div>

      <el-form ref="linkFormRef" :model="linkForm" :rules="mediaFormRules" label-width="96px">
        <el-form-item label="媒体类型" prop="mediaType">
          <!-- 能从 content type 推断出来就锁定，避免用户改成与文件不符的值 -->
          <el-input v-if="inferredMediaType" :model-value="inferredMediaLabel" disabled />
          <el-select
            v-else
            v-model="linkForm.mediaType"
            placeholder="请选择"
            style="width: 100%"
          >
            <el-option
              v-for="type in PRODUCT_MEDIA_TYPES"
              :key="type.value"
              :label="type.label"
              :value="type.value"
            />
          </el-select>
          <div class="form-tip">
            媒体类型必须与文件的内容类型一致（后端会校验），否则会报
            「mediaType does not match the file content type.」。
          </div>
        </el-form-item>

        <el-form-item label="设为主图" prop="main">
          <el-switch v-model="linkForm.main" :disabled="linkForm.mediaType !== 'IMAGE'" />
          <div class="form-tip">
            只有图片（IMAGE）可以设为主图；设为新主图会自动取消原主图。
            <template v-if="!hasMainImage">当前商品没有主图，已默认勾选。</template>
          </div>
        </el-form-item>

        <el-form-item label="排序" prop="sort">
          <el-input-number v-model="linkForm.sort" :min="0" :precision="0" />
        </el-form-item>

        <el-form-item label="替代文字" prop="altText">
          <el-input
            v-model="linkForm.altText"
            maxlength="255"
            show-word-limit
            placeholder="选填，最多 255 字符"
          />
        </el-form-item>
      </el-form>

      <template #footer>
        <button
          type="button"
          class="btn btn--ghost"
          :disabled="linkSubmitting"
          @click="handleLinkCancel"
        >
          取消
        </button>
        <button
          type="button"
          class="btn btn--primary"
          :disabled="linkSubmitting"
          @click="handleLinkSubmit"
        >
          {{ linkSubmitting ? '关联中…' : '确认关联' }}
        </button>
      </template>
    </el-dialog>

    <!-- 编辑：文件不可更换，只能调整类型 / 主图 / 排序 / 替代文字 -->
    <el-dialog data-functional-overlay="ProductMediaPanel" v-model="editDialogVisible" title="编辑媒体" width="560px" destroy-on-close>
      <p class="caption form-notice">文件不可更换，只能调整类型、主图、排序与替代文字。</p>

      <el-form ref="editFormRef" :model="editForm" :rules="mediaFormRules" label-width="96px">
        <el-form-item label="媒体类型" prop="mediaType">
          <el-select v-model="editForm.mediaType" placeholder="请选择" style="width: 100%">
            <el-option
              v-for="type in PRODUCT_MEDIA_TYPES"
              :key="type.value"
              :label="type.label"
              :value="type.value"
            />
          </el-select>
          <div class="form-tip">
            必须与文件的实际内容类型一致，改错会报
            「mediaType does not match the file content type.」，请谨慎修改。
          </div>
        </el-form-item>

        <el-form-item label="设为主图" prop="main">
          <el-switch v-model="editForm.main" :disabled="editForm.mediaType !== 'IMAGE'" />
          <div class="form-tip">
            只有图片（IMAGE）可以设为主图；设为新主图会自动取消原主图。
          </div>
        </el-form-item>

        <el-form-item label="排序" prop="sort">
          <el-input-number v-model="editForm.sort" :min="0" :precision="0" />
        </el-form-item>

        <el-form-item label="替代文字" prop="altText">
          <el-input
            v-model="editForm.altText"
            maxlength="255"
            show-word-limit
            placeholder="选填，最多 255 字符"
          />
        </el-form-item>
      </el-form>

      <template #footer>
        <button
          type="button"
          class="btn btn--ghost"
          :disabled="editSubmitting"
          @click="editDialogVisible = false"
        >
          取消
        </button>
        <button
          type="button"
          class="btn btn--primary"
          :disabled="editSubmitting"
          @click="handleEditSubmit"
        >
          {{ editSubmitting ? '保存中…' : '确定' }}
        </button>
      </template>
    </el-dialog>
  </section>
</template>

<style scoped>
/* 卡片标题行：左标题 + 右主操作（与 ProductSkuPanel 一致） */
.panel__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  margin-bottom: 14px;
}

.panel__head .h3 {
  margin: 0;
}

/* 非可编辑状态下的说明行 */
.panel__note {
  margin: 0 0 12px;
}

/* disabled 按钮不派发鼠标事件，包一层 span 让 tooltip 仍可触发 */
.action-item {
  display: inline-flex;
}

/* 媒体网格：沿用原型 repeat(3, 1fr) + gap 10px */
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

/* 主图高亮 */
.media-tile__frame--main {
  border-color: var(--primary);
}

.media-tile__meta {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
  margin-top: 4px;
}

.media-tile__caption {
  margin-top: 4px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

/* 磁贴行内动作：允许换行，避免窄列里按钮溢出 */
.media-tile__actions {
  display: flex;
  flex-wrap: wrap;
  margin-top: 2px;
}

/* 表单字段补充说明 */
.form-tip {
  margin-top: 6px;
  font-size: var(--fs-small);
  line-height: 1.5;
  color: var(--muted);
}

.form-notice {
  margin-bottom: 12px;
}

/* 行内危险操作：文字按钮的红色态（与 BrandList / ProductSkuPanel 一致） */
.btn--danger-text {
  color: var(--danger);
}

.btn--danger-text:hover {
  color: var(--danger);
  background: var(--danger-soft);
}

@media (max-width: 640px) {
  .media-grid {
    grid-template-columns: repeat(2, 1fr);
  }
}
</style>
