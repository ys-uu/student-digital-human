<template>
  <div class="metric">
    <div class="metric-label">{{ label }}</div>
    <div class="metric-value">
      <span class="number">{{ display }}</span>
      <span v-if="unit" class="unit">{{ unit }}</span>
    </div>
    <div v-if="hint" class="metric-hint">{{ hint }}</div>
  </div>
</template>

<script setup>
import { onUnmounted, ref, watch } from 'vue'

const props = defineProps({
  label: { type: String, required: true },
  value: { type: Number, default: 0 },
  unit: { type: String, default: '' },
  decimals: { type: Number, default: 0 },
  hint: { type: String, default: '' }
})

const display = ref(format(props.value))
let current = props.value
let frame = null

function format(value) {
  const fixed = Number(value || 0).toFixed(props.decimals)
  return props.decimals > 0 ? fixed : Number(fixed).toLocaleString('zh-CN')
}

function animate(target) {
  const from = current
  const to = Number(target || 0)
  if (from === to) {
    display.value = format(to)
    return
  }
  const startAt = performance.now()
  const duration = 600
  const step = (now) => {
    const progress = Math.min((now - startAt) / duration, 1)
    const eased = 1 - Math.pow(1 - progress, 3)
    display.value = format(from + (to - from) * eased)
    if (progress < 1) {
      frame = requestAnimationFrame(step)
    } else {
      current = to
    }
  }
  if (frame) cancelAnimationFrame(frame)
  frame = requestAnimationFrame(step)
}

watch(() => props.value, (value) => animate(value))

onUnmounted(() => {
  if (frame) cancelAnimationFrame(frame)
})
</script>

<style scoped>
.metric {
  display: flex;
  flex-direction: column;
  justify-content: center;
  gap: 4px;
  padding: var(--space-3);
  line-height: 1.3;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-sm);
  min-width: 0;
}

.metric-label {
  font-size: var(--text-sm);
  color: var(--color-muted);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.metric-value {
  display: flex;
  align-items: baseline;
  gap: 4px;
}

.number {
  font-size: 26px;
  font-weight: 600;
  color: var(--color-primary);
  font-variant-numeric: tabular-nums;
  letter-spacing: 0.5px;
}

.unit {
  font-size: var(--text-xs);
  color: var(--color-text-secondary);
}

.metric-hint {
  font-size: 11px;
  color: var(--color-text-secondary);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
</style>
