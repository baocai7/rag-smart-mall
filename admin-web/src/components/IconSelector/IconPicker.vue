<script setup lang="ts">
/**
 * 图标选择器表单控件（IconPicker）。
 * 封装只读输入框与图标选择弹窗，支持 v-model 双向绑定、图标预览及清空操作。
 */
import { ref } from 'vue'
import { Icon } from '@iconify/vue'
import IconSelector from './index.vue'

const props = withDefaults(defineProps<{
  /** 当前选中的图标名称（支持 v-model） */
  modelValue?: string
  /** 输入框占位提示 */
  placeholder?: string
  /** 是否允许清空已选图标 */
  clearable?: boolean
  /** 是否禁用交互 */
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

/**
 * 打开图标选择弹窗；点击输入框或右侧按钮时触发，
 * 确认选择后向外同步 `update:modelValue` 与 `change` 事件。
 */
const handleOpen = () => {
  if (props.disabled) return
  iconSelectorRef.value?.open(props.modelValue, (iconName) => {
    emit('update:modelValue', iconName)
    emit('change', iconName)
  })
}

/**
 * 清空已选图标；点击输入框清空按钮时触发，通知父组件置空值。
 */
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
