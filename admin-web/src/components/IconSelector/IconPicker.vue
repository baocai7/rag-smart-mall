<script setup lang="ts">
import { ref } from 'vue'
import { Icon } from '@iconify/vue'
import IconSelector from './index.vue'

const props = withDefaults(defineProps<{
  modelValue?: string
  placeholder?: string
  clearable?: boolean
  disabled?: boolean
}>(), {
  modelValue: '',
  placeholder: '请选择图标',
  clearable: true,
  disabled: false
})

const emit = defineEmits<{
  'update:modelValue': [value: string]
  change: [value: string]
}>()

// index.vue 通过 defineExpose 暴露的方法
interface IconSelectorExposed {
  open: (current: string, callback: (iconName: string) => void) => void
  close: () => void
}

const iconSelectorRef = ref<IconSelectorExposed | null>(null)

const handleOpen = () => {
  if (props.disabled) return
  iconSelectorRef.value?.open(props.modelValue, (iconName) => {
    emit('update:modelValue', iconName)
    emit('change', iconName)
  })
}

const handleClear = () => {
  emit('update:modelValue', '')
  emit('change', '')
}
</script>

<template>
  <div class="icon-picker" :class="{ 'is-disabled': disabled }">
    <el-input
      :model-value="modelValue"
      :placeholder="placeholder"
      :clearable="clearable"
      :disabled="disabled"
      readonly
      @click="handleOpen"
      @clear="handleClear"
    >
      <template #prefix>
        <div class="icon-preview" v-if="modelValue">
          <Icon :icon="modelValue" width="16" />
        </div>
        <div class="icon-preview-empty" v-else>
          <Icon icon="mdi:magnify" width="16" />
        </div>
      </template>
      <template #append>
        <el-button @click="handleOpen" :disabled="disabled">
          选择图标
        </el-button>
      </template>
    </el-input>

    <IconSelector ref="iconSelectorRef" />
  </div>
</template>

<style scoped>
.icon-picker {
  width: 100%;
}
.icon-picker :deep(.el-input__wrapper) {
  cursor: pointer;
}
.icon-picker.is-disabled :deep(.el-input__wrapper) {
  cursor: not-allowed;
}
.icon-preview, .icon-preview-empty {
  display: flex;
  align-items: center;
  justify-content: center;
  height: 100%;
  color: #606266;
}
html.dark .icon-preview, html.dark .icon-preview-empty {
  color: #a3a6ad;
}
</style>
