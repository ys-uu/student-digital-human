<!--
  FilterBar —— 查询筛选栏（PPT 第 13 页 FORM + 第 21 页 CHECKLIST）
  ---------------------------------------------------------------
  规范要求：
    1. 标签在输入框上方，不挤进框内、不用 placeholder 代替标签；
    2. 输入框宽度贴合预期内容，不用 800px 拉满；
    3. 查询按钮是主操作（主色），重置是次操作（描边）；
    4. 屏幕宽度 < 640px 时纵向堆叠，不横向滚动。

  用法：
    <FilterBar @submit="search" @reset="reset">
      <FilterField label="账号" for-id="f-login-account">
        <el-input id="f-login-account" v-model="query.account" placeholder="如 T20002" clearable />
      </FilterField>
      <FilterField label="登录结果" for-id="f-login-result">
        <el-select id="f-login-result" v-model="query.result" clearable />
      </FilterField>
    </FilterBar>
-->
<template>
  <form class="es-filter" role="search" @submit.prevent="$emit('submit')">
    <div class="es-filter__fields">
      <slot />
    </div>
    <div class="es-filter__actions">
      <el-button type="primary" native-type="submit" :loading="loading">查询</el-button>
      <el-button :disabled="loading" @click="$emit('reset')">重置</el-button>
      <slot name="extra" />
    </div>
  </form>
</template>

<script setup>
defineProps({
  loading: { type: Boolean, default: false }
})
defineEmits(['submit', 'reset'])
</script>

<style scoped>
.es-filter {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: var(--space-3);
  flex-wrap: wrap;
  padding: var(--space-3);
  margin-bottom: var(--space-3);
  background: var(--color-surface-2);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-lg);
}

.es-filter__fields {
  display: flex;
  /* 顶部对齐：标签始终齐平，提示文案只在各自字段下方延伸，不挤压相邻字段 */
  align-items: flex-start;
  gap: var(--space-3);
  flex-wrap: wrap;
  min-width: 0;
}

.es-filter__actions {
  display: flex;
  /* 字段结构为「标签 + 控件 + 提示行」，标签与提示行等高，
     居中即与控件行对齐，换行或提示变长时也不会偏移 */
  align-self: center;
  align-items: center;
  gap: var(--space-2);
  flex-wrap: wrap;
}

/* 手机：字段纵向堆叠，按钮占满一行方便点按 */
@media (max-width: 639px) {
  .es-filter {
    flex-direction: column;
    align-items: stretch;
  }

  .es-filter__fields {
    flex-direction: column;
    align-items: stretch;
  }

  .es-filter__actions :deep(.el-button) {
    flex: 1 1 auto;
  }
}
</style>