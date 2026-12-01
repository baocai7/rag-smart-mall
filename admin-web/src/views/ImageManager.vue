<script setup lang="ts">
/**
 * 示例图库与嵌入式图片选择界面，共用搜索、分页、预览和选中逻辑。
 * 初始图片为静态外链；新增通过 FileReader 生成本地数据 URL，删除也只修改本组件列表。
 */
import '@/styles/functional-pages.scss'
import { ref, computed } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Icon } from '@iconify/vue'
import AdminPagination from '@/components/common/AdminPagination.vue'

// 图库图片数据结构
type ImageItem = {
  id: number
  url: string
  name: string
  size: string
  createTime: string
}

type SelectMode = 'single' | 'multiple'

const props = withDefaults(defineProps<{
  // 是否作为组件模式使用 (供 ImagePicker 使用)
  isComponent?: boolean
  // 组件模式下的选择模式：'single' | 'multiple'
  selectMode?: SelectMode
  // 已经选中的图片 ID 列表
  selectedIds?: number[]
}>(), {
  isComponent: false,
  selectMode: 'single',
  selectedIds: () => []
})

const emit = defineEmits<{
  select: [images: ImageItem[]]
}>()

// 模拟图库数据
const imageList = ref<ImageItem[]>([
  { id: 1, url: 'https://images.unsplash.com/photo-1506744626753-1fa44df31c78?auto=format&fit=crop&w=400&q=80', name: '风景1.jpg', size: '1.2MB', createTime: '2023-10-01 10:00:00' },
  { id: 2, url: 'https://images.unsplash.com/photo-1472214103451-9374bd1c798e?auto=format&fit=crop&w=400&q=80', name: '风景2.jpg', size: '2.1MB', createTime: '2023-10-02 11:30:00' },
  { id: 3, url: 'https://images.unsplash.com/photo-1465146344425-f00d5f5c8f07?auto=format&fit=crop&w=400&q=80', name: '森林.jpg', size: '1.5MB', createTime: '2023-10-03 09:15:00' },
  { id: 4, url: 'https://images.unsplash.com/photo-1501785888041-af3ef285b470?auto=format&fit=crop&w=400&q=80', name: '湖泊.jpg', size: '3.0MB', createTime: '2023-10-04 14:20:00' },
  { id: 5, url: 'https://images.unsplash.com/photo-1475924156734-496f6cac6ec1?auto=format&fit=crop&w=400&q=80', name: '海岸.jpg', size: '1.8MB', createTime: '2023-10-05 16:45:00' },
  { id: 6, url: 'https://images.unsplash.com/photo-1447752875215-b2761acb3c5d?auto=format&fit=crop&w=400&q=80', name: '山脉.jpg', size: '2.4MB', createTime: '2023-10-06 08:10:00' },
  { id: 7, url: 'https://images.unsplash.com/photo-1433086966358-54859d0ed716?auto=format&fit=crop&w=400&q=80', name: '瀑布.jpg', size: '1.9MB', createTime: '2023-10-07 13:25:00' },
  { id: 8, url: 'https://images.unsplash.com/photo-1441974231531-c6227db76b6e?auto=format&fit=crop&w=400&q=80', name: '星空.jpg', size: '4.2MB', createTime: '2023-10-08 20:00:00' }
])

const searchText = ref<string>('')
const currentPage = ref<number>(1)
const pageSize = ref<number>(12)
const selectedImages = ref<number[]>([...props.selectedIds])

// 预览相关
const previewVisible = ref<boolean>(false)
const currentPreviewUrl = ref<string>('')

const filteredImages = computed<ImageItem[]>(() => {
  return imageList.value.filter(img => img.name.toLowerCase().includes(searchText.value.toLowerCase()))
})

const paginatedImages = computed<ImageItem[]>(() => {
  const start = (currentPage.value - 1) * pageSize.value
  const end = start + pageSize.value
  return filteredImages.value.slice(start, end)
})

// 模拟上传
const fileInput = ref<HTMLInputElement | null>(null)
const triggerUpload = (): void => {
  fileInput.value?.click()
}

// 读取浏览器选中文件用于本地预览，不上传到对象存储，也不创建服务端 fileId。
const handleFileChange = (e: Event): void => {
  const target = e.target as HTMLInputElement
  const file = target.files?.[0]
  if (!file) return

  // 模拟上传过程
  const reader = new FileReader()
  reader.onload = (event: ProgressEvent<FileReader>): void => {
    imageList.value.unshift({
      id: Date.now(),
      url: event.target?.result as string,
      name: file.name,
      size: (file.size / 1024 / 1024).toFixed(2) + 'MB',
      createTime: new Date().toLocaleString()
    })
    ElMessage.success('上传成功')
  }
  reader.readAsDataURL(file)
  target.value = '' // 清空 input
}

const handleDelete = (id: number, event?: MouseEvent): void => {
  if (event) event.stopPropagation()
  ElMessageBox.confirm('确定要删除这张图片吗？', '提示', {
    type: 'warning'
  }).then(() => {
    imageList.value = imageList.value.filter(img => img.id !== id)
    // 如果删除的是已选中的，也要移除
    selectedImages.value = selectedImages.value.filter(selectedId => selectedId !== id)
    ElMessage.success('删除成功')
  }).catch(() => {})
}

const handlePreview = (url: string, event?: MouseEvent): void => {
  if (event) event.stopPropagation()
  currentPreviewUrl.value = url
  previewVisible.value = true
}

// 仅在嵌入组件模式派发选择结果；单选立即返回，多选按当前列表汇总。
const handleSelect = (img: ImageItem): void => {
  if (!props.isComponent) return // 非组件模式不处理点击选中

  if (props.selectMode === 'single') {
    selectedImages.value = [img.id]
    emit('select', [img])
  } else {
    const index = selectedImages.value.indexOf(img.id)
    if (index > -1) {
      selectedImages.value.splice(index, 1)
    } else {
      selectedImages.value.push(img.id)
    }
    const selectedData = imageList.value.filter(item => selectedImages.value.includes(item.id))
    emit('select', selectedData)
  }
}

const isSelected = (id: number): boolean => {
  return selectedImages.value.includes(id)
}
</script>

<template>
  <div data-functional-page="ImageManager" class="image-manager" :class="{ 'is-component': isComponent }">
    <!--
      ⚠️ 本页是**框架自带的示例图库**：列表来自组件内置的静态数据，图片是 unsplash 外链，
      既不是本系统的商品图片，离线环境也加载不出来。仅在独立页面显示提示；
      作为图片选择器被内嵌（isComponent）时不显示，避免干扰表单。
    -->
    <div v-if="!isComponent" class="notice notice--warn">
      <div class="notice__body">
        <div class="notice__title">示例图库 · 非真实数据</div>
        <div class="notice__desc">
          列表为框架内置的<strong>静态示例数据</strong>，图片来自外部 CDN
          （<strong>离线环境无法加载</strong>），与商城商品图片无关。
          商品媒体请在「商品管理 → 商品详情」中上传与维护（走后端对象存储）。
        </div>
      </div>
    </div>
    <!-- 头部操作区 -->
    <div class="im-header">
      <div class="im-actions">
        <el-button type="primary" @click="triggerUpload">
          <template #icon><Icon icon="mdi:upload" /></template>
          上传图片
        </el-button>
        <el-button type="danger" :disabled="selectedImages.length === 0" v-if="!isComponent">
          <template #icon><Icon icon="mdi:delete" /></template>
          批量删除
        </el-button>
        <input type="file" ref="fileInput" accept="image/*" hidden @change="handleFileChange" />
      </div>
      <div class="im-search">
        <el-input
          v-model="searchText"
          placeholder="搜索图片名称..."
          clearable
          style="width: 250px"
        >
          <template #prefix>
            <Icon icon="mdi:magnify" />
          </template>
        </el-input>
      </div>
    </div>

    <!-- 图片列表区 -->
    <div class="im-body">
      <div v-if="paginatedImages.length === 0" class="im-empty">
        <el-empty description="暂无图片数据" />
      </div>
      <div v-else class="im-grid">
        <div
          v-for="img in paginatedImages"
          :key="img.id"
          class="im-item"
          :class="{ 'is-selected': isSelected(img.id), 'is-selectable': isComponent }"
          @click="handleSelect(img)"
        >
          <div class="im-img-wrapper">
            <el-image
              :src="img.url"
              fit="cover"
              class="im-img"
              lazy
            >
              <template #placeholder>
                <div class="im-img-placeholder">
                  <Icon icon="mdi:image-outline" width="24" />
                </div>
              </template>
            </el-image>
            
            <!-- 组件模式：选中状态遮罩 -->
            <div v-if="isComponent && isSelected(img.id)" class="im-select-mask">
              <Icon icon="mdi:check-circle" width="32" color="#fff" />
            </div>

            <!-- 非组件模式：操作遮罩 -->
            <div v-if="!isComponent" class="im-hover-mask">
              <span class="im-mask-btn" @click="handlePreview(img.url, $event)" title="预览">
                <Icon icon="mdi:eye" width="20" />
              </span>
              <span class="im-mask-btn im-mask-btn-danger" @click="handleDelete(img.id, $event)" title="删除">
                <Icon icon="mdi:delete" width="20" />
              </span>
            </div>
          </div>
          <div class="im-info">
            <div class="im-name" :title="img.name">{{ img.name }}</div>
            <div class="im-meta">
              <span>{{ img.size }}</span>
            </div>
          </div>
        </div>
      </div>
    </div>

    <!-- 分页区 -->
    <div class="im-footer" v-if="filteredImages.length > 0">
      <AdminPagination
        v-model:current-page="currentPage"
        v-model:page-size="pageSize"
        :page-sizes="[12, 24, 36, 48]"
        :total="filteredImages.length"
      />
    </div>

    <!-- 图片预览弹窗 (仅非组件模式或手动触发) -->
    <el-dialog data-functional-overlay="ImageManager" v-model="previewVisible" title="图片预览" width="800px" append-to-body>
      <div style="text-align: center;">
        <img :src="currentPreviewUrl" style="max-width: 100%; max-height: 60vh; object-fit: contain;" />
      </div>
    </el-dialog>
  </div>
</template>

<style scoped>
.image-manager {
  display: flex;
  flex-direction: column;
  height: 100%;
  background: var(--surface);
  border-radius: 8px;
  padding: 20px;
}

html.dark .image-manager {
  background: var(--primary);
}

.image-manager.is-component {
  padding: 0;
  height: 500px; /* 固定高度供弹窗使用 */
}

.im-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 20px;
}

.im-body {
  flex: 1;
  overflow-y: auto;
  min-height: 200px;
}

.im-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(160px, 1fr));
  gap: 16px;
}

.im-item {
  border: 1px solid #e5e7eb;
  border-radius: 8px;
  overflow: hidden;
  transition: all 0.2s;
  background: var(--surface);
}

html.dark .im-item {
  border-color: var(--line);
  background: var(--primary);
}

.im-item.is-selectable {
  cursor: pointer;
}

.im-item.is-selectable:hover {
  border-color: var(--el-color-primary);
}

.im-item.is-selected {
  border-color: var(--el-color-primary);
  box-shadow: 0 0 0 2px rgba(var(--el-color-primary-rgb), 0.2);
}

.im-img-wrapper {
  position: relative;
  width: 100%;
  padding-top: 100%; /* 1:1 占位 */
  background: var(--bg);
  overflow: hidden;
}

html.dark .im-img-wrapper {
  background: var(--primary);
}

.im-img {
  position: absolute;
  top: 0;
  left: 0;
  width: 100%;
  height: 100%;
}

.im-img-placeholder {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 100%;
  height: 100%;
  color: var(--ink-2);
}

.im-hover-mask {
  position: absolute;
  inset: 0;
  background: rgba(0, 0, 0, 0.5);
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 12px;
  opacity: 0;
  transition: opacity 0.2s;
}

.im-item:hover .im-hover-mask {
  opacity: 1;
}

.im-mask-btn {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 36px;
  height: 36px;
  border-radius: 50%;
  background: rgba(255, 255, 255, 0.2);
  color: var(--on-accent-ink);
  cursor: pointer;
  transition: all 0.2s;
}

.im-mask-btn:hover {
  background: var(--el-color-primary);
}

.im-mask-btn-danger:hover {
  background: var(--el-color-danger);
}

.im-select-mask {
  position: absolute;
  inset: 0;
  background: rgba(var(--el-color-primary-rgb), 0.4);
  display: flex;
  align-items: center;
  justify-content: center;
}

.im-info {
  padding: 8px 10px;
}

.im-name {
  font-size: 13px;
  color: var(--ink);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  margin-bottom: 4px;
}

html.dark .im-name {
  color: var(--ink-2);
}

.im-meta {
  font-size: 12px;
  color: var(--ink-2);
  display: flex;
  justify-content: space-between;
}

.im-footer {
  margin-top: 20px;
  display: flex;
  justify-content: flex-end;
}
</style>
