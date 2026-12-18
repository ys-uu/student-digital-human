<template>
  <main class="enrollment-workspace">
    <div class="enrollment-container">
      <RouterLink class="enrollment-back" :to="back">← 返回工作台</RouterLink>
      <h1>{{ title }}</h1>
      <slot />
    </div>
  </main>
</template>

<script setup>
defineProps({
  title: { type: String, required: true },
  /** 可以是路径字符串，也可以是带 query 的 router location 对象 */
  back: { type: [String, Object], required: true }
})
</script>

<style>
.enrollment-workspace {
  min-height: 100vh;
  padding: clamp(16px, 4vw, 42px);
  background: var(--bg, #f5f7fb);
  color: var(--text, #1f2937);
}
.enrollment-container { max-width: 1080px; margin: 0 auto; }
.enrollment-back { color: var(--accent, #2563eb); text-decoration: none; }
.enrollment-container h1 { margin: 14px 0 20px; color: inherit; font-size: clamp(25px, 4vw, 35px); }
.enrollment-panel {
  padding: clamp(14px, 3vw, 24px);
  border: 1px solid var(--border, #dce2ec);
  border-radius: var(--radius, 12px);
  background: var(--surface, #fff);
  box-shadow: var(--shadow);
}
.enrollment-toolbar { display: flex; flex-wrap: wrap; gap: 10px; margin-bottom: 14px; align-items: center; }
.enrollment-toolbar .el-button { margin-left: 0; }
.enrollment-toolbar .el-input { max-width: 300px; }
.enrollment-alert { margin-bottom: 14px; }
.enrollment-pagination { margin-top: 16px; }
</style>
