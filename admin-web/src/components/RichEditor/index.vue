<script setup lang="ts">
import { ref, shallowRef, onBeforeUnmount, watch } from 'vue'
import { Editor, Toolbar } from '@wangeditor/editor-for-vue'
import type { IDomEditor } from '@wangeditor/editor'
import '@wangeditor/editor/dist/css/style.css'

interface UploadImageResult {
  code: number
  data: {
    url: string
    alt: string
    href: string
  }
}

type InsertImageFn = (url: string, alt?: string, href?: string) => void

const props = withDefaults(defineProps<{
  modelValue?: string
  placeholder?: string
  height?: string | number
  disabled?: boolean
}>(), {
  modelValue: '',
  placeholder: '请输入内容...',
  height: 400,
  disabled: false
})

const emit = defineEmits<{
  'update:modelValue': [value: string]
  change: [value: string]
}>()

// 编辑器实例，必须用 shallowRef，重要！
const editorRef = shallowRef<IDomEditor>()

// 内容 HTML
const valueHtml = ref<string>(props.modelValue)

// 监听外部传值变化
watch(
  () => props.modelValue,
  (val) => {
    if (val !== valueHtml.value) {
      valueHtml.value = val
    }
  }
)

const toolbarConfig = {
  excludeKeys: [
    'fullScreen' // 排除全屏，因为有时会导致样式问题
  ]
}

const editorConfig = {
  placeholder: props.placeholder,
  readOnly: props.disabled,
  MENU_CONF: {
    uploadImage: {
      // 模拟上传图片的配置，实际项目中请替换为真实接口
      server: '/api/upload',
      fieldName: 'file',
      maxFileSize: 5 * 1024 * 1024, // 5M
      maxNumberOfFiles: 10,
      allowedFileTypes: ['image/*'],
      // 自定义插入图片
      customInsert(res: UploadImageResult, insertFn: InsertImageFn) {
        // res 即服务端的返回结果
        // 从 res 中找到 url alt href ，然后插图图片
        if (res.code === 200) {
          insertFn(res.data.url, res.data.alt, res.data.href)
        } else {
          console.error('上传失败', res)
        }
      }
    }
  }
}

// 组件销毁时，也及时销毁编辑器，重要！
onBeforeUnmount(() => {
  const editor = editorRef.value
  if (editor == null) return
  editor.destroy()
})

// 编辑器回调函数
const handleCreated = (editor: IDomEditor) => {
  editorRef.value = editor
  // 可以在这里获取到 editor 实例进行更多操作
}

const handleChange = (_editor: IDomEditor) => {
  emit('update:modelValue', valueHtml.value)
  emit('change', valueHtml.value)
}

// 动态控制编辑器状态
watch(
  () => props.disabled,
  (val) => {
    const editor = editorRef.value
    if (editor == null) return
    if (val) {
      editor.disable()
    } else {
      editor.enable()
    }
  }
)
</script>

<template>
  <div class="rich-editor-container" :class="{ 'is-disabled': disabled }">
    <Toolbar
      style="border-bottom: 1px solid #ccc"
      :editor="editorRef"
      :defaultConfig="toolbarConfig"
      mode="default"
    />
    <Editor
      :style="{ height: typeof height === 'number' ? height + 'px' : height, overflowY: 'hidden' }"
      v-model="valueHtml"
      :defaultConfig="editorConfig"
      mode="default"
      @onCreated="handleCreated"
      @onChange="handleChange"
    />
  </div>
</template>

<style scoped>
.rich-editor-container {
  border: 1px solid #e5e7eb;
  border-radius: 4px;
  overflow: hidden;
  z-index: 100; /* 保证工具栏的层级 */
}

html.dark .rich-editor-container {
  border-color: #374151;
}

.rich-editor-container.is-disabled {
  opacity: 0.7;
  cursor: not-allowed;
}

/* 覆盖 wangeditor 默认样式以适应主题 */
:deep(.w-e-toolbar) {
  background-color: #f9fafb !important;
}

html.dark :deep(.w-e-toolbar) {
  background-color: #1f2937 !important;
  border-bottom-color: #374151 !important;
}

:deep(.w-e-text-container) {
  background-color: #ffffff !important;
}

html.dark :deep(.w-e-text-container) {
  background-color: #111827 !important;
  color: #e5e7eb !important;
}

html.dark :deep(.w-e-text-container [data-slate-editor]) {
  color: #e5e7eb;
}

html.dark :deep(.w-e-menu-item) {
  color: #d1d5db !important;
}

html.dark :deep(.w-e-menu-item:hover) {
  background-color: #374151 !important;
}

html.dark :deep(.w-e-bar-divider) {
  background-color: #4b5563 !important;
}
</style>
