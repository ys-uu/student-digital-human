<template>
  <footer class="cc-foot">
    <template v-if="tab === 'courses'">
      <button type="button" :disabled="!staffReady" @click="$emit('form', 'staff')">指定教师</button>
      <button type="button" :disabled="!active" @click="$emit('form', 'offering')">安排开课 →</button>
    </template>
    <template v-else>
      <button v-if="tab === 'classes'" type="button" @click="$emit('roster')">查看与分配成员 →</button>
      <button v-else type="button" @click="$emit('form', 'assignment')">调整分配 →</button>
      <button type="button" class="remove" :disabled="deleteDisabled"
        @click="$emit('remove')">删除</button>
    </template>
  </footer>
</template>

<script setup>
defineProps({ tab: String, active: Boolean, staffReady: Boolean, deleteDisabled: Boolean })
defineEmits(['form', 'roster', 'remove'])
</script>

<style scoped src="../../styles/course-list.css"></style>
<style scoped>
.cc-foot { gap: 12px; flex-wrap: wrap; }
.cc-foot button { border: 0; padding: 6px 0; background: transparent; color: inherit; font: inherit; cursor: pointer; }
.cc-foot button:hover:enabled { text-decoration: underline; }
.cc-foot .remove { color: var(--color-danger); }
.cc-foot button:disabled { color: var(--color-muted); opacity: .6; cursor: not-allowed; }
</style>
