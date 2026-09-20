<script setup lang="ts">
import { computed } from 'vue'

interface Props {
  variant?: 'primary' | 'secondary' | 'ghost' | 'text' | 'danger'
  size?: 'small' | 'medium' | 'large'
  type?: 'button' | 'submit' | 'reset'
  loading?: boolean
  disabled?: boolean
  iconOnly?: boolean
  accessibleLabel?: string
}

const props = withDefaults(defineProps<Props>(), {
  variant: 'primary',
  size: 'medium',
  type: 'button',
  loading: false,
  disabled: false,
  iconOnly: false,
})

const emit = defineEmits<{
  click: [event: MouseEvent]
}>()

const className = computed(() => [
  'btn',
  props.variant === 'primary' ? 'btn--primary' : null,
  props.variant === 'ghost' || props.variant === 'secondary' ? 'btn--ghost' : null,
  props.variant === 'text' ? 'btn--text' : null,
  props.variant === 'danger' ? 'btn--danger' : null,
  props.size === 'small' ? 'btn--sm' : null,
  props.size === 'large' ? 'btn--lg' : null,
  props.iconOnly ? 'btn--icon' : null,
])

function onClick(event: MouseEvent) {
  if (props.loading || props.disabled) {
    event.preventDefault()
    return
  }
  emit('click', event)
}
</script>

<template>
  <button
    :type="type"
    class="app-button"
    :class="className"
    :disabled="disabled || loading"
    :aria-busy="loading"
    :aria-label="iconOnly ? accessibleLabel : undefined"
    @click="onClick"
  >
    <span v-if="loading" class="app-button__spin" aria-hidden="true" />
    <slot />
  </button>
</template>

<style scoped>
.app-button {
  gap: 8px;
}

.app-button:disabled {
  opacity: 0.42;
  cursor: not-allowed;
}

.btn--danger {
  color: #fff;
  background: var(--danger);
  border-color: var(--danger);
}

.btn--icon {
  width: var(--tap-size);
  padding-inline: 0;
}

.app-button__spin {
  width: 14px;
  height: 14px;
  border: 2px solid rgba(255, 255, 255, 0.4);
  border-top-color: currentColor;
  border-radius: 50%;
  animation: app-button-rotate 0.7s linear infinite;
}

@keyframes app-button-rotate {
  to {
    transform: rotate(360deg);
  }
}

@media (prefers-reduced-motion: reduce) {
  .app-button__spin {
    animation: none;
    opacity: 0.7;
  }
}
</style>
