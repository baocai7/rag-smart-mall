<script setup lang="ts">
/** 文件上传视图，复用 useUpload 的进度、错误和取消能力；accept 仅为选择器提示，实际校验另行执行。 */
import { useUpload, validateUploadFile } from '@/composables/useUpload'
import AppButton from './AppButton.vue'

interface Props {
  url: string
  accept?: string
  label?: string
}

const props = withDefaults(defineProps<Props>(), {
  accept: '.pdf,.docx,.png,.jpg,.jpeg,.txt,.webp',
  label: '选择文件',
})

const emit = defineEmits<{
  uploaded: [value: unknown]
  failed: []
}>()

const { uploading, progress, error, upload, cancel } = useUpload(props.url)

/** 仅处理首个文件，并立即清空选择器以允许再次选择同一文件；校验或上传失败统一发 failed。 */
async function onChange(event: Event) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  input.value = ''
  if (!file) return
  try {
    validateUploadFile(file)
    const result = await upload(file)
    emit('uploaded', result)
  } catch {
    emit('failed')
  }
}
</script>

<template>
  <div class="app-upload">
    <label class="app-upload__picker">
      <input type="file" :accept="accept" :disabled="uploading" @change="onChange" />
      <span>{{ label }}</span>
    </label>
    <p v-if="uploading">上传中 {{ progress }}%</p>
    <p v-else-if="error" class="app-upload__error">{{ error.message }}</p>
    <AppButton v-if="uploading" variant="text" size="small" @click="cancel">取消</AppButton>
  </div>
</template>

<style scoped>
.app-upload {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px;
}

.app-upload__picker {
  display: inline-flex;
  min-height: 44px;
  align-items: center;
  padding: 0 16px;
  border: 1px solid var(--line);
  border-radius: 980px;
  color: var(--ink);
  cursor: pointer;
}

.app-upload__picker input {
  position: absolute;
  width: 1px;
  height: 1px;
  overflow: hidden;
  clip: rect(0 0 0 0);
}

.app-upload p {
  margin: 0;
  color: var(--muted);
  font-size: 13px;
}

.app-upload__error {
  color: var(--danger);
}
</style>
