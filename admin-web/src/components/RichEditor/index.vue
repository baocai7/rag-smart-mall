<script setup lang="ts">
/**
 * 富文本表单封装：以 HTML 字符串同步 v-model，编辑器实例由组件持有并在卸载前销毁。
 * 图片上传仍配置为 /api/upload；这里的地址和返回码判断不代表已接入商品媒体上传契约。
 */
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
// 编辑器内部包含 DOM 与复杂对象，使用浅层引用，避免 Vue 深度代理第三方实例。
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
      // 上传地址占位配置：编辑器会按此地址发请求，不能据此认定后端已支持上传。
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

// 将编辑器绑定的 HTML 同时发送给双向绑定与业务监听方；本组件不保存正文。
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
  border: 1px solid var(--line);
  border-radius: 4px;
  overflow: hidden;
  z-index: 100; /* 保证工具栏的层级 */
}

.rich-editor-container.is-disabled {
  opacity: 0.7;
  cursor: not-allowed;
}
</style>

<style>
/* wangEditor 自带的工具栏 / 正文底色是浅色写死的，必须覆盖才能跟随主题。
   注意不能用 scoped + `html.dark X`：scoped 会把 scope 属性挂到 `html.dark` 上
   （编译成 `html.dark[data-v-x] X`），而 <html> 永远不会有组件的 scope 属性，
   规则永不命中 —— 之前的暗色覆盖就是这样失效的。这里改用非 scoped 块 + 原型令牌，
   一套规则同时成立明暗两种主题。 */
.rich-editor-container .w-e-toolbar {
  background-color: var(--primary-softer) !important;
  border-bottom-color: var(--line) !important;
}

.rich-editor-container .w-e-text-container {
  background-color: var(--surface) !important;
  color: var(--ink) !important;
}

.rich-editor-container .w-e-text-container [data-slate-editor] {
  color: var(--ink);
}

.rich-editor-container .w-e-menu-item {
  color: var(--ink-2) !important;
}

.rich-editor-container .w-e-menu-item:hover {
  background-color: var(--primary-soft) !important;
}

.rich-editor-container .w-e-bar-divider {
  background-color: var(--line) !important;
}
</style>
