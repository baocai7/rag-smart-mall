<script setup lang="ts">
/** 组合通用弹窗与危险操作确认；可要求输入目标名称，最终操作由父组件响应 confirm 执行。 */
import { computed, ref, watch } from 'vue'
import AppButton from './AppButton.vue'
import AppDialog from './AppDialog.vue'

interface Props {
  modelValue: boolean
  title: string
  description: string
  confirmText?: string
  danger?: boolean
  requireName?: string
  busy?: boolean
}

const props = withDefaults(defineProps<Props>(), {
  confirmText: '确认',
  danger: false,
  busy: false,
})

const emit = defineEmits<{
  'update:modelValue': [value: boolean]
  confirm: []
  cancel: []
}>()

const typedName = ref('')

/** 每次重新打开均清空已输入名称，避免沿用上一次确认。 */
watch(
  () => props.modelValue,
  (open) => {
    if (open) typedName.value = ''
  },
)

/** 忙碌时不可确认；需要名称时对用户输入去首尾空白后作精确比较。 */
const canConfirm = computed(() => {
  if (props.busy) return false
  if (!props.requireName) return true
  return typedName.value.trim() === props.requireName
})

function onConfirm() {
  if (!canConfirm.value) return
  emit('confirm')
}
</script>

<template>
  <AppDialog
    :model-value="modelValue"
    :title="title"
    :busy="busy"
    @update:model-value="emit('update:modelValue', $event)"
    @cancel="emit('cancel')"
  >
    <p>{{ description }}</p>
    <label v-if="requireName" class="confirm-name">
      <span>输入 {{ requireName }} 以确认</span>
      <input v-model="typedName" :aria-label="`输入 ${requireName} 以确认`" autocomplete="off" />
    </label>
    <template #actions>
      <AppButton variant="text" :disabled="busy" @click="emit('update:modelValue', false); emit('cancel')">
        取消
      </AppButton>
      <AppButton :variant="danger ? 'danger' : 'primary'" :loading="busy" :disabled="!canConfirm" @click="onConfirm">
        {{ confirmText }}
      </AppButton>
    </template>
  </AppDialog>
</template>

<style scoped>
.confirm-name {
  display: grid;
  gap: 8px;
  margin-top: 16px;
  color: var(--ink-2);
  font-size: 13px;
}

.confirm-name input {
  min-height: 44px;
  padding: 0 12px;
  border: 1px solid var(--line);
  border-radius: 12px;
}
</style>
