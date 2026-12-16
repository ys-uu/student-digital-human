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
      :breadcrumb="[{ text: '工作台', to: '/admin' }, { text: '权限与系统' }, { text: '日志管理' }]"
      back-to="/admin"
      back-text="返回工作台">
      <template #actions>
        <el-button @click="refresh">刷新</el-button>
      </template>
    </PageHeader>
-->
<template>
  <header class="es-page-header">
    <!-- 面包屑：语义化 nav + aria-current 标记当前页 -->
    <nav v-if="breadcrumb.length" class="es-breadcrumb" aria-label="面包屑导航">
      <template v-for="(item, index) in breadcrumb" :key="`${item.text}-${index}`">
        <RouterLink v-if="item.to" class="es-breadcrumb__link" :to="item.to">{{ item.text }}</RouterLink>
        <span v-else class="es-breadcrumb__text" :aria-current="index === breadcrumb.length - 1 ? 'page' : undefined">
          {{ item.text }}
        </span>
        <span v-if="index < breadcrumb.length - 1" class="es-breadcrumb__sep" aria-hidden="true">/</span>
      </template>
    </nav>

    <div class="es-page-header__main">
      <div class="es-page-header__text">
        <!-- 返回上级：内页必备，避免死胡同 -->
        <RouterLink v-if="backTo" class="es-back" :to="backTo">
          <span aria-hidden="true">←</span>{{ backText }}
        </RouterLink>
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
defineProps({
  title: { type: String, required: true },
  description: { type: String, default: '' },
  /** [{ text: '工作台', to: '/admin' }, { text: '日志管理' }] —— 最后一项无 to 即为当前页 */
  breadcrumb: { type: Array, default: () => [] },
  /** 可以是路径字符串，也可以是带 query 的 router location 对象 */
  backTo: { type: [String, Object], default: '' },
  backText: { type: String, default: '返回上一级' }
})
</script>

<style scoped>
.es-page-header {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
  margin-bottom: var(--space-4);
}

.es-breadcrumb {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: var(--space-1);
  font-size: var(--text-xs);
  color: var(--color-muted);
}

.es-breadcrumb__link {
  color: var(--color-muted);
  text-decoration: none;
}

.es-breadcrumb__link:hover {
  color: var(--color-primary);
  text-decoration: underline;
}

.es-breadcrumb__text {
  color: var(--color-text-secondary);
}

.es-breadcrumb__text[aria-current='page'] {
  color: var(--color-text-strong);
  font-weight: var(--weight-medium);
}

.es-breadcrumb__sep {
  color: var(--color-placeholder);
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

.es-back {
  display: inline-flex;
  align-items: center;
  gap: var(--space-1);
  align-self: flex-start;
  min-height: 24px;
  padding: 0 var(--space-2);
  margin-left: calc(-1 * var(--space-2));
  border-radius: var(--radius-sm);
  font-size: var(--text-xs);
  color: var(--color-text-secondary);
  text-decoration: none;
}

.es-back:hover {
  color: var(--color-primary);
  background: var(--color-primary-soft);
  text-decoration: none;
}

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