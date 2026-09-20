<script setup lang="ts">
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

onMounted(() => {
  if (props.modelValue) dialog.value?.showModal()
})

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
