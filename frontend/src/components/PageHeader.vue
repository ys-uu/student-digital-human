<!--
  PageHeader —— 页面标题区（PPT 第 14 页 NAV「页面标题与导航项对应」）
  ---------------------------------------------------------------
  规范要求：
    1. 页面标题与左侧导航项文案一致（同名，不换近义词）；
    2. 每页只出现一次 28px 主标题；
    3. 内页必须提供返回上级的入口（不做死胡同页）；
    4. 面包屑告诉用户层级路径。

  用法：
    <PageHeader
      title="日志管理"
      description="查询登录日志、操作日志与运行日志。"
      back-to="/admin"
      back-text="返回">
      <template #actions>
        <el-button @click="refresh">刷新</el-button>
      </template>
    </PageHeader>
-->
<template>
  <header class="es-page-header">
    <BackLink v-if="backTo || breadcrumb.length" :breadcrumb="breadcrumb" :page-title="title" :to="backTo" :text="backText" />
    <div class="es-page-header__main card-hero">
      <div class="es-page-header__text">
        <h1 class="es-page-header__title">{{ title }}</h1>
        <p v-if="description" class="es-page-header__desc">{{ description }}</p>
      </div>
      <div v-if="$slots.actions" class="es-page-header__actions">
        <slot name="actions" />
      </div>
    </div>
  </header>
</template>

<script setup>
import BackLink from '@/components/BackLink.vue'

defineProps({
  title: { type: String, required: true },
  description: { type: String, default: '' },
  /** 首项由侧栏分组自动生成。传入后续层级，最后一项为当前页。 */
  breadcrumb: { type: Array, default: () => [] },
  /** 可以是路径字符串，也可以是带 query 的 router location 对象 */
  backTo: { type: [String, Object], default: '' },
  backText: { type: String, default: '返回' }
})
</script>

<style scoped>
.es-page-header {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
  margin-bottom: var(--space-4);
}

.es-page-header__main {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: var(--space-3);
  flex-wrap: wrap;
}

.es-page-header__text {
  display: flex;
  flex-direction: column;
  gap: var(--space-1);
  min-width: 0;
}

/* .es-back 样式统一放在 src/style.css（全站唯一），此处不再重复定义 */

.es-page-header__title {
  font-size: var(--text-xl);
  font-weight: var(--weight-semibold);
  color: var(--color-text-strong);
}

.es-page-header__desc {
  font-size: var(--text-sm);
  color: var(--color-muted);
  max-width: 72ch;
}

.es-page-header__actions {
  display: flex;
  align-items: center;
  gap: var(--space-2);
  flex-wrap: wrap;
}

/* 手机：操作按钮换行到标题下方，不挤压标题 */
@media (max-width: 639px) {
  .es-page-header__main {
    flex-direction: column;
    align-items: stretch;
  }
}
</style>