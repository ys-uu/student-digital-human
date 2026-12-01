<template>
  <el-radio-group v-if="question.question_type === 1 && choices.length"
                  :model-value="modelValue" :disabled="disabled" @update:model-value="emit('update:modelValue', $event)">
    <el-radio v-for="choice in choices" :key="choice.key" :value="choice.key">
      {{ choice.key }}. {{ choice.text }}
    </el-radio>
  </el-radio-group>
  <el-checkbox-group v-else-if="question.question_type === 2 && choices.length"
                     :model-value="selected" :disabled="disabled" @update:model-value="emit('update:modelValue', $event.join(','))">
    <el-checkbox v-for="choice in choices" :key="choice.key" :value="choice.key">
      {{ choice.key }}. {{ choice.text }}
    </el-checkbox>
  </el-checkbox-group>
  <el-radio-group v-else-if="question.question_type === 3"
                  :model-value="modelValue" :disabled="disabled" @update:model-value="emit('update:modelValue', $event)">
    <el-radio value="对">对</el-radio>
    <el-radio value="错">错</el-radio>
  </el-radio-group>
  <el-input v-else :model-value="modelValue" :disabled="disabled" :maxlength="10000"
            :type="question.question_type >= 5 ? 'textarea' : 'text'" :rows="3"
            :placeholder="question.question_type <= 2 ? '填写选项字母' : '填写你的答案'"
            @update:model-value="emit('update:modelValue', $event)" />
</template>

<script setup>
import { computed } from 'vue'

const props = defineProps({
  question: { type: Object, required: true },
  modelValue: { type: String, default: '' },
  disabled: Boolean
})
const emit = defineEmits(['update:modelValue'])

const choices = computed(() => {
  const options = props.question.options
  if (Array.isArray(options)) {
    return options.map((option, index) => {
      const fallback = String.fromCharCode(65 + index)
      if (typeof option === 'string') return { key: fallback, text: option }
      const key = option?.key ?? option?.label ?? fallback
      return { key, text: option?.text ?? option?.content ?? option?.value ?? '' }
    })
  }
  if (options && typeof options === 'object') {
    return Object.entries(options).sort(([first], [second]) => first.localeCompare(second))
      .map(([key, text]) => ({ key, text }))
  }
  return []
})
const selected = computed(() => (props.modelValue.toUpperCase().match(/[A-Z]/g) || []))
</script>
