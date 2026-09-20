<script setup lang="ts">
defineProps<{
  errors: Record<string, string>
  title?: string
}>()

const emit = defineEmits<{
  focusField: [field: string]
}>()
</script>

<template>
  <div v-if="Object.keys(errors).length" class="form-error-summary" role="alert" tabindex="-1">
    <p class="typo-caption">{{ title || '请修正以下问题后重试' }}</p>
    <ul>
      <li v-for="(message, field) in errors" :key="field">
        <button type="button" class="form-error-summary__link" @click="emit('focusField', String(field))">
          {{ message }}
        </button>
      </li>
    </ul>
  </div>
</template>

<style scoped>
.form-error-summary {
  padding: 12px 16px;
  margin-bottom: 16px;
  border: 1px solid var(--danger);
  border-radius: var(--radius-md);
  background: var(--danger-soft);
}

.form-error-summary p {
  margin: 0 0 8px;
  font-weight: 600;
}

.form-error-summary ul {
  margin: 0;
  padding-left: 18px;
}

.form-error-summary__link {
  min-height: 44px;
  padding: 0;
  border: 0;
  background: transparent;
  color: var(--danger);
  text-align: left;
  cursor: pointer;
}
</style>
