<template>
  <p v-if="isChoiceQuestion && !choices.length" class="hw-muted">这道选择题没有配置选项。</p>
  <el-radio-group v-else-if="question.question_type === 1 || question.question_type === 3"
                  class="answer-options" :aria-label="question.content"
                  :model-value="modelValue" :disabled="disabled" @update:model-value="emit('update:modelValue', $event)">
    <el-radio v-for="choice in choices" :key="choice.key" :value="choice.key" border>
      {{ choice.text }}
    </el-radio>
  </el-radio-group>
  <el-checkbox-group v-else-if="question.question_type === 2" class="answer-options" :aria-label="question.content"
                     :model-value="selected" :disabled="disabled" @update:model-value="emit('update:modelValue', $event.join(','))">
    <el-checkbox v-for="choice in choices" :key="choice.key" :value="choice.key" border>
      {{ choice.text }}
    </el-checkbox>
  </el-checkbox-group>
  <el-input v-else :model-value="modelValue" :disabled="disabled" :maxlength="10000"
            :type="question.question_type >= 5 ? 'textarea' : 'text'" :rows="3"
            placeholder="填写你的答案"
            @update:model-value="emit('update:modelValue', $event)" />
</template>

<script setup>
import { computed } from 'vue'
import { questionChoices } from './shared'

const props = defineProps({
  question: { type: Object, required: true },
  modelValue: { type: String, default: '' },
  disabled: Boolean
})
const emit = defineEmits(['update:modelValue'])

const isChoiceQuestion = computed(() => [1, 2].includes(props.question.question_type))
const choices = computed(() => props.question.question_type === 3
  ? [{ key: '对', text: '对' }, { key: '错', text: '错' }]
  : questionChoices(props.question.options).map(({ key, text }) => ({ key, text: `${key}. ${text}` })))
const selected = computed(() => (props.modelValue.toUpperCase().match(/[A-Z]/g) || []))
</script>

<style scoped>
.answer-options {
  display: flex;
  flex-direction: column;
  align-items: stretch;
  gap: 8px;
}

.answer-options :deep(.el-radio),
.answer-options :deep(.el-checkbox) {
  min-height: 36px;
  height: auto;
  margin: 0;
  padding-block: var(--space-2);
  white-space: normal;
}

.answer-options :deep(.el-radio__label),
.answer-options :deep(.el-checkbox__label) {
  min-width: 0;
  overflow-wrap: anywhere;
}
</style>
