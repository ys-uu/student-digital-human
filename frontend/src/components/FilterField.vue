<!--
  FilterField —— 表单字段容器（PPT 第 13 页 FORM「标签在输入框上方」）
  ---------------------------------------------------------------
  规范要求：
    1. 标签永远显式可见，绑定 for/id（坑 4：label 用 for 绑定 input）；
    2. 必填项标红星 + 文字说明，不只靠颜色；
    3. 错误就地红框 + 文字，不用弹窗糊一句「表单错误」。

  用法：
    <FilterField label="账号" for-id="f-account" required :error="errors.account">
      <el-input id="f-account" v-model="form.account" />
    </FilterField>
-->
<template>
  <div class="es-field" :class="{ 'is-invalid': !!error }">
    <label class="es-field__label" :for="forId">
      {{ label }}
      <span v-if="required" class="es-field__required" aria-hidden="true">*</span>
      <span v-if="required" class="es-visually-hidden">（必填）</span>
    </label>
    <div class="es-field__control">
      <slot />
    </div>
    <p v-if="error" class="es-field__error" role="alert">{{ error }}</p>
    <p v-else-if="hint" class="es-field__hint">{{ hint }}</p>
  </div>
</template>

<script setup>
defineProps({
  label: { type: String, required: true },
  /** 必须与内部 input 的 id 一致，否则读屏软件读不出标签 */
  forId: { type: String, required: true },
  required: { type: Boolean, default: false },
  error: { type: String, default: '' },
  hint: { type: String, default: '' }
})
</script>

<style scoped>
.es-field {
  display: flex;
  flex-direction: column;
  gap: var(--space-1);
  min-width: 0;
}

.es-field__label {
  font-size: var(--text-xs);
  font-weight: var(--weight-medium);
  color: var(--color-text-secondary);
}

.es-field__required {
  color: var(--color-danger);
  margin-left: 2px;
}

.es-field__control {
  min-width: 0;
}

/* 错误就地提示：红框 + 文字，不只靠颜色 */
.es-field.is-invalid :deep(.el-input__wrapper),
.es-field.is-invalid :deep(.el-textarea__inner) {
  box-shadow: 0 0 0 1px var(--color-danger) inset;
}

.es-field__error {
  font-size: var(--text-xs);
  color: var(--color-danger);
  display: flex;
  align-items: center;
  gap: var(--space-1);
}

.es-field__error::before {
  content: '!';
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 14px;
  height: 14px;
  flex: none;
  border-radius: 50%;
  background: var(--color-danger);
  color: var(--color-surface);
  font-size: 10px;
  font-weight: var(--weight-bold);
}

.es-field__hint {
  font-size: var(--text-xs);
  color: var(--color-muted);
}
</style>