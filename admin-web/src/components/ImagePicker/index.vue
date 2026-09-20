<script setup lang="ts">
import { ref, computed } from 'vue'
import { Icon } from '@iconify/vue'
import ImageManager from '@/views/ImageManager.vue'

type ImagePickerMode = 'single' | 'multiple'

interface SelectedImage {
  url: string
  [key: string]: unknown
}

const props = withDefaults(defineProps<{
  modelValue?: string | string[]
  mode?: ImagePickerMode
  limit?: number
  disabled?: boolean
}>(), {
  modelValue: '',
  mode: 'single',
  limit: 9,
  disabled: false
})

const emit = defineEmits<{
  'update:modelValue': [value: string | string[]]
  change: [value: string | string[]]
}>()

const dialogVisible = ref<boolean>(false)
const selectedImages = ref<SelectedImage[]>([])

// 将外部传入的 modelValue 转为统一的数组格式用于展示
const previewList = computed<string[]>(() => {
  if (!props.modelValue) return []
  return Array.isArray(props.modelValue) ? props.modelValue : [props.modelValue]
})

const openDialog = () => {
  if (props.disabled) return
  dialogVisible.value = true
  selectedImages.value = [] // 每次打开清空当前弹窗内的选中状态
}

const handleSelect = (data: SelectedImage[]) => {
  selectedImages.value = data
}

const handleConfirm = () => {
  if (selectedImages.value.length === 0) {
    dialogVisible.value = false
    return
  }

  const urls = selectedImages.value.map(img => img.url)

  if (props.mode === 'single') {
    emit('update:modelValue', urls[0])
    emit('change', urls[0])
  } else {
    // 多选模式，追加或替换取决于业务需求，这里做简单替换
    const result = urls.slice(0, props.limit)
    emit('update:modelValue', result)
    emit('change', result)
  }

  dialogVisible.value = false
}

const handleRemove = (index: number) => {
  if (props.disabled) return

  if (props.mode === 'single') {
    emit('update:modelValue', '')
    emit('change', '')
  } else {
    const newVal = [...props.modelValue]
    newVal.splice(index, 1)
    emit('update:modelValue', newVal)
    emit('change', newVal)
  }
}
</script>

<template>
  <div class="image-picker" :class="{ 'is-disabled': disabled }">
    <!-- 预览区域 -->
    <div class="ip-preview-list">
      <div 
        v-for="(url, index) in previewList" 
        :key="index"
        class="ip-preview-item"
      >
        <el-image :src="url" fit="cover" class="ip-img" />
        <div class="ip-hover-mask" v-if="!disabled">
          <Icon icon="mdi:delete" width="20" class="ip-delete-icon" @click="handleRemove(index)" />
        </div>
      </div>
      
      <!-- 上传按钮 (单选且没图时，或多选且没达到限制时显示) -->
      <div 
        class="ip-trigger" 
        v-if="!disabled && ((mode === 'single' && previewList.length === 0) || (mode === 'multiple' && previewList.length < limit))"
        @click="openDialog"
      >
        <Icon icon="mdi:plus" width="24" />
        <span class="ip-trigger-text">选择图片</span>
      </div>
    </div>

    <!-- 图库选择弹窗 -->
    <el-dialog 
      v-model="dialogVisible" 
      title="选择图片" 
      width="900px" 
      append-to-body
      destroy-on-close
    >
      <div class="ip-dialog-content">
        <ImageManager 
          is-component 
          :select-mode="mode" 
          @select="handleSelect" 
        />
      </div>
      <template #footer>
        <span class="dialog-footer">
          <div class="ip-selected-info">
            已选择: <span class="highlight">{{ selectedImages.length }}</span> 张
          </div>
          <div>
            <el-button @click="dialogVisible = false">取消</el-button>
            <el-button type="primary" @click="handleConfirm" :disabled="selectedImages.length === 0">
              确定
            </el-button>
          </div>
        </span>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.image-picker {
  display: inline-block;
  width: 100%;
}

.ip-preview-list {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.ip-preview-item, .ip-trigger {
  width: 100px;
  height: 100px;
  border-radius: 6px;
  overflow: hidden;
  border: 1px dashed #d1d5db;
  position: relative;
  box-sizing: border-box;
}

html.dark .ip-preview-item, html.dark .ip-trigger {
  border-color: #4b5563;
}

.ip-img {
  width: 100%;
  height: 100%;
}

.ip-hover-mask {
  position: absolute;
  inset: 0;
  background: rgba(0, 0, 0, 0.5);
  display: flex;
  align-items: center;
  justify-content: center;
  opacity: 0;
  transition: opacity 0.2s;
}

.ip-preview-item:hover .ip-hover-mask {
  opacity: 1;
}

.ip-delete-icon {
  color: #fff;
  cursor: pointer;
}

.ip-delete-icon:hover {
  color: #ef4444;
}

.ip-trigger {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  background: #f9fafb;
  color: #6b7280;
  cursor: pointer;
  transition: all 0.2s;
}

html.dark .ip-trigger {
  background: #1f2937;
  color: #9ca3af;
}

.ip-trigger:hover {
  border-color: var(--el-color-primary);
  color: var(--el-color-primary);
}

.image-picker.is-disabled .ip-trigger {
  cursor: not-allowed;
  background: #f3f4f6;
  opacity: 0.7;
}

.ip-trigger-text {
  font-size: 12px;
  margin-top: 4px;
}

.ip-dialog-content {
  margin: -10px; /* 抵消 dialog 默认 padding，让内部自适应 */
}

.dialog-footer {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.ip-selected-info {
  font-size: 13px;
  color: #6b7280;
}

.ip-selected-info .highlight {
  color: var(--el-color-primary);
  font-weight: bold;
}
</style>
