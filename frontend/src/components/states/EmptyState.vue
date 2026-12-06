<!--
  EmptyState —— 空数据状态（PPT 第 15 页 STATES / 坑 3）
  ---------------------------------------------------------------
  规范要求：插图 + 「暂无数据」+ 引导操作按钮，不能只留一片空白。
  用法：
    <EmptyState
      title="暂无日志记录"
      description="调整筛选条件后重试，或等待系统产生新的操作。"
      action-text="重置筛选"
      @action="reset" />
-->
<template>
  <div class="es-empty" role="status" aria-live="polite">
    <div class="es-empty__icon" aria-hidden="true">
      <svg viewBox="0 0 64 64" fill="none" stroke="currentColor" stroke-width="2.4">
        <rect x="10" y="14" width="44" height="36" rx="4" />
        <path d="M10 26h44" stroke-linecap="round" />
        <path d="M22 36h20M22 42h12" stroke-linecap="round" />
      </svg>
    </div>
    <p class="es-empty__title">{{ title }}</p>
    <p v-if="description" class="es-empty__desc">{{ description }}</p>
    <el-button v-if="actionText" type="primary" :disabled="loading" @click="$emit('action')">
      {{ actionText }}
    </el-button>
    <slot />
  </div>
</template>

<script setup>
defineProps({
  title: { type: String, default: '暂无数据' },
  description: { type: String, default: '' },
  actionText: { type: String, default: '' },
  loading: { type: Boolean, default: false }
})
defineEmits(['action'])
</script>

<style scoped>
.es-empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: var(--space-2);
  padding: var(--space-6) var(--space-4);
  text-align: center;
}

.es-empty__icon {
  width: 56px;
  height: 56px;
  color: var(--color-disabled);
  margin-bottom: var(--space-1);
}

.es-empty__icon svg {
  width: 100%;
  height: 100%;
}

/* 标题 16px（--text-md），说明 12px（--text-xs）：层级靠字号差，不靠颜色花 */
.es-empty__title {
  font-size: var(--text-md);
  font-weight: var(--weight-semibold);
  color: var(--color-text-strong);
}

.es-empty__desc {
  font-size: var(--text-xs);
  color: var(--color-muted);
  max-width: 42ch;
  margin-bottom: var(--space-2);
}
</style>