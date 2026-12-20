<template>
  <slot v-if="embedded" />
  <main v-else class="enrollment-workspace">
    <div class="enrollment-container">
      <!-- 返回上级：由 BackLink 统一渲染（规范 §7 不做死胡同页） -->
      <BackLink :page-title="title" class="enrollment-back" :to="back" />
      <header class="card-hero">
        <h1>{{ title }}</h1>
        <Icon name="book" class="header-icon" aria-hidden="true" />
      </header>
      <slot />
    </div>
  </main>
</template>

<script setup>
import Icon from './Icon.vue'
import BackLink from '@/components/BackLink.vue'

defineProps({
  embedded: Boolean,
  title: { type: String, required: true },
  /** 可以是路径字符串，也可以是带 query 的 router location 对象 */
  back: { type: [String, Object], required: true }
})
</script>

<style>
/* .es-back 样式统一在 src/style.css，这里只补与标题的间距 */
.enrollment-back { margin-bottom: var(--space-2); }
.enrollment-panel {
  padding: clamp(14px, 3vw, 24px);
  border: 1px solid var(--border, var(--color-border));
  border-radius: var(--radius, 12px);
  background: var(--surface, var(--color-surface));
  box-shadow: var(--shadow);
}
.enrollment-toolbar { display: flex; flex-wrap: wrap; gap: 10px; margin-bottom: 14px; align-items: center; }
.enrollment-toolbar .el-button { margin-left: 0; }
.enrollment-toolbar .el-input { max-width: 300px; }
.enrollment-alert { margin-bottom: 14px; }
.enrollment-pagination { margin-top: 16px; }
</style>
