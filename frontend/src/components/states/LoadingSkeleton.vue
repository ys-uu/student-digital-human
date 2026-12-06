<!--
  LoadingSkeleton —— 加载中状态（PPT 第 15 页 STATES / 坑 3）
  ---------------------------------------------------------------
  规范要求：骨架屏或 spinner，同时禁用重复操作，避免「页面空白像卡死」。

  用法：
    <LoadingSkeleton v-if="loading" variant="table" :rows="8" />
    <LoadingSkeleton v-if="loading" variant="card" :rows="3" />
    <LoadingSkeleton v-if="loading" variant="text" :rows="4" />
-->
<template>
  <div class="es-skeleton" role="status" aria-live="polite" aria-busy="true">
    <span class="es-visually-hidden">加载中</span>

    <!-- 表格骨架：与真实表格同结构，避免内容出现时跳动 -->
    <template v-if="variant === 'table'">
      <div class="es-skeleton__row es-skeleton__row--head">
        <span v-for="c in columns" :key="`h-${c}`" class="es-skeleton__cell" />
      </div>
      <div v-for="r in rows" :key="`r-${r}`" class="es-skeleton__row">
        <span v-for="c in columns" :key="`c-${r}-${c}`" class="es-skeleton__cell" />
      </div>
    </template>

    <!-- 卡片骨架 -->
    <template v-else-if="variant === 'card'">
      <div v-for="r in rows" :key="`card-${r}`" class="es-skeleton__card">
        <span class="es-skeleton__block es-skeleton__block--title" />
        <span class="es-skeleton__block" />
        <span class="es-skeleton__block es-skeleton__block--short" />
      </div>
    </template>

    <!-- 文本骨架 -->
    <template v-else>
      <span
        v-for="r in rows"
        :key="`t-${r}`"
        class="es-skeleton__block"
        :class="{ 'es-skeleton__block--short': r === rows }"
      />
    </template>
  </div>
</template>

<script setup>
defineProps({
  variant: {
    type: String,
    default: 'table',
    validator: (v) => ['table', 'card', 'text'].includes(v)
  },
  rows: { type: Number, default: 6 },
  columns: { type: Number, default: 5 }
})
</script>

<style scoped>
.es-skeleton {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
  padding: var(--space-4) 0;
}

.es-skeleton__row {
  display: grid;
  grid-template-columns: repeat(v-bind(columns), minmax(0, 1fr));
  gap: var(--space-3);
  padding: var(--space-2) 0;
  border-bottom: 1px solid var(--color-border);
}

.es-skeleton__row--head {
  border-bottom-width: 2px;
  border-bottom-color: var(--color-border-strong);
}

.es-skeleton__cell,
.es-skeleton__block {
  display: block;
  height: 12px;
  border-radius: var(--radius-sm);
  background: linear-gradient(
    90deg,
    var(--color-surface-3) 25%,
    var(--color-surface-2) 37%,
    var(--color-surface-3) 63%
  );
  background-size: 400% 100%;
  animation: es-shimmer 1.4s ease-in-out infinite;
}

.es-skeleton__block {
  height: 14px;
}

.es-skeleton__block--title {
  height: 20px;
  width: 40%;
}

.es-skeleton__block--short {
  width: 62%;
}

.es-skeleton__card {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
  padding: var(--space-3);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-lg);
  background: var(--color-surface);
}

@keyframes es-shimmer {
  0% {
    background-position: 100% 50%;
  }
  100% {
    background-position: 0 50%;
  }
}

@media (prefers-reduced-motion: reduce) {
  .es-skeleton__cell,
  .es-skeleton__block {
    animation: none;
  }
}
</style>