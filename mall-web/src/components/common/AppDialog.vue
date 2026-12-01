<script setup lang="ts">
/** 以原生 dialog 承载受控模态框，modelValue 是开关来源，确认业务由父组件执行。 */
import { nextTick, onMounted, onUnmounted, ref, watch } from 'vue'
import AppButton from './AppButton.vue'

interface Props {
  modelValue: boolean
  title: string
  width?: 'sm' | 'md' | 'lg'
  closeOnBackdrop?: boolean
  busy?: boolean
}

const props = withDefaults(defineProps<Props>(), {
  width: 'md',
  closeOnBackdrop: false,
  busy: false,
})

const emit = defineEmits<{
  'update:modelValue': [value: boolean]
  confirm: []
  cancel: []
  closed: []
}>()

const dialog = ref<HTMLDialogElement | null>(null)

/** 忙碌时阻止取消/关闭；确认仅发事件并更新开关，本组件不等待父组件业务完成。 */
function close(reason: 'cancel' | 'confirm' | 'closed' = 'closed') {
  if (props.busy && reason !== 'confirm') return
  emit('update:modelValue', false)
  if (reason === 'cancel') emit('cancel')
  if (reason === 'confirm') emit('confirm')
}

function onBackdrop(event: MouseEvent) {
  if (!props.closeOnBackdrop || event.target !== dialog.value) return
  close('cancel')
}

function onCancel(event: Event) {
  event.preventDefault()
  close('cancel')
}

/** 等待 DOM 更新后同步原生开关，避免重复 showModal；closed 在监听到外部关闭状态时发出。 */
watch(
  () => props.modelValue,
  async (open) => {
    await nextTick()
    const node = dialog.value
    if (!node) return
    if (open && !node.open) node.showModal()
    if (!open && node.open) {
      node.close()
      emit('closed')
    }
  },
)

/** 初次即为打开状态时补开弹窗；后续开关变化由监听器负责。 */
onMounted(() => {
  if (props.modelValue) dialog.value?.showModal()
})

/** 卸载时关闭仍打开的原生弹窗，释放模态遮罩。 */
onUnmounted(() => {
  if (dialog.value?.open) dialog.value.close()
})
</script>

<template>
  <dialog
    ref="dialog"
    class="app-dialog"
    :class="`app-dialog--${width}`"
    :aria-labelledby="'app-dialog-title'"
    :aria-busy="busy"
    @click="onBackdrop"
    @cancel="onCancel"
  >
    <form class="app-dialog__panel" method="dialog" @submit.prevent="close('confirm')">
      <h2 id="app-dialog-title">{{ title }}</h2>
      <div class="app-dialog__body">
        <slot />
      </div>
      <div class="app-dialog__actions">
        <slot name="actions">
          <AppButton variant="text" :disabled="busy" @click="close('cancel')">取消</AppButton>
          <AppButton type="submit" :loading="busy">确认</AppButton>
        </slot>
      </div>
    </form>
  </dialog>
</template>

<style scoped>
.app-dialog {
  width: min(calc(100vw - 32px), 420px);
  padding: 0;
  border: 0;
  border-radius: 18px;
  background: transparent;
}

.app-dialog--sm {
  width: min(calc(100vw - 32px), 360px);
}

.app-dialog--lg {
  width: min(calc(100vw - 32px), 560px);
}

.app-dialog::backdrop {
  background: rgba(29, 29, 31, 0.36);
}

.app-dialog__panel {
  padding: 28px;
  background: var(--surface);
  border-radius: 18px;
}

.app-dialog h2 {
  margin: 0 0 12px;
  font-size: 21px;
  font-weight: 600;
}

.app-dialog__body {
  color: var(--ink-2);
  font-size: 15px;
  line-height: 1.55;
}

.app-dialog__actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  margin-top: 24px;
}
</style>
