<!--
  ErrorState —— 加载失败状态（PPT 第 15 页 STATES / 坑 3）
  ---------------------------------------------------------------
  规范要求：错误提示 + 「重试」按钮 + 说明原因；
  不把原始 500 / 堆栈直接糊在页面上（原则一：术语一致；坑 3：不抛原始错误码）。

  用法：
    <ErrorState
      :message="loadError"
      retry-text="重新加载"
      @retry="fetchList" />
-->
<template>
  <div class="es-error" role="alert">
    <div class="es-error__icon" aria-hidden="true">
      <svg viewBox="0 0 64 64" fill="none" stroke="currentColor" stroke-width="2.4">
        <circle cx="32" cy="32" r="22" />
        <path d="M32 20v16" stroke-linecap="round" />
        <circle cx="32" cy="44" r="1.6" fill="currentColor" stroke="none" />
      </svg>
    </div>
    <p class="es-error__title">{{ title }}</p>
    <p class="es-error__desc">{{ friendlyMessage }}</p>
    <el-button type="primary" @click="$emit('retry')">{{ retryText }}</el-button>
    <slot />
  </div>
</template>

<script setup>
import { computed } from 'vue'

const props = defineProps({
  title: { type: String, default: '加载失败' },
  /** 原始错误信息，仅用于把技术细节降级成可读文案，不会原样展示 */
  message: { type: String, default: '' },
  retryText: { type: String, default: '重试' }
})

defineEmits(['retry'])

/**
 * 把后端 / 网络异常翻译成用户能看懂的话（坑 3：请求失败给「重试」，不抛原始错误码）。
 * 原则一「术语一致」：同类错误全站用同一句话。
 */
const friendlyMessage = computed(() => {
  const raw = (props.message || '').toLowerCase()
  if (!raw) return '网络开小差了，请稍后重试。'
  if (raw.includes('timeout') || raw.includes('超时')) return '请求超时，请检查网络后重试。'
  if (raw.includes('network') || raw.includes('failed to fetch')) return '网络连接失败，请检查网络后重试。'
  if (raw.includes('401') || raw.includes('登录')) return '登录状态已失效，请重新登录。'
  if (raw.includes('403') || raw.includes('权限')) return '没有访问该数据的权限，请联系管理员。'
  if (raw.includes('500') || raw.includes('502') || raw.includes('503')) return '服务暂时不可用，请稍后重试。'
  return '数据加载失败，请点击下方按钮重试。'
})
</script>

<style scoped>
.es-error {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: var(--space-2);
  padding: var(--space-6) var(--space-4);
  text-align: center;
}

/* 错误图标用语义危险色，但旁边必须有文字说明——不只靠颜色传达 */
.es-error__icon {
  width: 56px;
  height: 56px;
  color: var(--color-danger);
  margin-bottom: var(--space-1);
}

.es-error__icon svg {
  width: 100%;
  height: 100%;
}

.es-error__title {
  font-size: var(--text-md);
  font-weight: var(--weight-semibold);
  color: var(--color-text-strong);
}

.es-error__desc {
  font-size: var(--text-xs);
  color: var(--color-muted);
  max-width: 42ch;
  margin-bottom: var(--space-2);
}
</style>