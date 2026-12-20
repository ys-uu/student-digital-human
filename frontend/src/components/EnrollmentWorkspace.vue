<template>
  <slot v-if="embedded" />
  <main v-else class="enrollment-workspace">
    <div class="enrollment-container">
      <!-- 返回上级：由 BackLink 统一渲染（规范 §7 不做死胡同页） -->
      <BackLink class="enrollment-back" :to="back" />
      <h1>{{ title }}</h1>
      <slot />
    </div>
  </main>
</template>

<script setup>
import BackLink from '@/components/BackLink.vue'

defineProps({
  embedded: Boolean,
  title: { type: String, required: true },
  /** 可以是路径字符串，也可以是带 query 的 router location 对象 */
  back: { type: [String, Object], required: true }
})
</script>

<style>
.enrollment-workspace {
  min-height: 100vh;
  padding: clamp(16px, 4vw, 42px);
  background: var(--bg, var(--color-surface-3));
  color: var(--text);
}
.enrollment-container { max-width: 1080px; margin: 0 auto; }
/* .es-back 样式统一在 src/style.css，这里只补与标题的间距 */
.enrollment-back { margin-bottom: var(--space-2); }
.enrollment-container h1 { margin: 14px 0 20px; color: inherit; font-size: clamp(25px, 4vw, 35px); }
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
