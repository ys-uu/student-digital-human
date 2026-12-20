<template>
  <div class="tmc-toolbar">
    <div class="tmc-filters" role="group" aria-label="管理类别">
      <button v-for="group in groups" :key="group.key" type="button" class="tmc-filter"
        :class="{ active: tab === group.key }" :aria-pressed="tab === group.key" @click="tab = group.key">
        {{ group.label }} <em>{{ group.rows.length }}</em>
      </button>
    </div>
    <div class="tmc-actions">
      <el-select v-model="college" clearable filterable placeholder="全部学院" aria-label="按学院筛选">
        <el-option v-for="item in colleges" :key="item" :value="item" />
      </el-select>
      <el-input v-model="keyword" clearable placeholder="搜索名称或编号" aria-label="搜索名称或编号" />
      <el-button :loading="busy" @click="$emit('refresh')">刷新</el-button>
      <el-button type="primary" :disabled="createDisabled"
        @click="$emit('create')">{{ createLabel }}</el-button>
    </div>
  </div>
</template>

<script setup>
defineProps({ groups: Array, colleges: Array, busy: Boolean, createLabel: String, createDisabled: Boolean })
defineEmits(['refresh', 'create'])
const tab = defineModel('tab')
const college = defineModel('college')
const keyword = defineModel('keyword')
</script>

<style scoped src="../../styles/course-list.css"></style>
<style scoped>
.tmc-actions { flex-wrap: wrap; max-width: 100%; }
.tmc-actions .el-select { width: 144px; }
.tmc-actions .el-input { width: 190px; }
.tmc-actions .el-button { margin: 0; }
@media (max-width: 620px) {
  .tmc-actions .el-select, .tmc-actions .el-input { flex: 1 1 135px; }
  .tmc-filter { padding: 0 9px; gap: 4px; }
}
</style>
