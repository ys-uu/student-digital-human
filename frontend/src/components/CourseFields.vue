<template>
  <el-form-item label="课程模板">
    <el-select v-model="source" filterable clearable placeholder="选择课程自动填充，或直接填写" @change="fill">
      <el-option v-for="item in templates" :key="item.id" :value="item.id"
        :label="[item.courseName, item.college, item.courseCode].filter(Boolean).join(' · ')" />
    </el-select>
  </el-form-item>
  <el-form-item label="课程名称" required>
    <el-input v-model="name" maxlength="100" />
  </el-form-item>
  <el-form-item label="所属学院" required>
    <el-select v-model="college" filterable placeholder="选择已有学院" no-data-text="暂无学院，请先完善师生档案">
      <el-option v-for="item in colleges" :key="item" :value="item" />
    </el-select>
  </el-form-item>
  <el-form-item label="学分" required>
    <el-select v-model="credit" filterable placeholder="选择学分">
      <el-option v-for="n in credits" :key="n" :value="n" :label="String(n)" />
    </el-select>
  </el-form-item>
</template>

<script setup>
import { computed } from 'vue'
const props = defineProps({ templates: Array, colleges: Array })
const emit = defineEmits(['template'])
const source = defineModel('source')
const name = defineModel('name')
const college = defineModel('college')
const credit = defineModel('credit')
const credits = computed(() => {
  const values = new Set(Array.from({ length: 21 }, (_, i) => i / 2))
  if (credit.value != null) values.add(credit.value)
  return [...values].sort((a, b) => a - b)
})

function fill(id) {
  const item = props.templates.find(row => row.id === id)
  if (!item) return
  name.value = item.courseName
  if (item.college?.trim()) college.value = item.college.trim()
  credit.value = item.credit == null ? null : Number(item.credit)
  emit('template', item)
}
</script>
