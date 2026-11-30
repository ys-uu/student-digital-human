<template>
  <RoleConsole :role="role" />
  <el-button v-if="role === 'admin'" class="reminder-entry" type="primary" @click="goReminder">
    学习提醒演示控制台
  </el-button>
</template>

<script setup>
import { computed } from 'vue'
import { useRouter } from 'vue-router'
import RoleConsole from '../../components/RoleConsole.vue'
import { useUserStore } from '../../stores/user'

const userStore = useUserStore()
const router = useRouter()
const role = computed(() => (userStore.roleName === 'teacher' ? 'teacher' : 'admin'))
const goReminder = () => router.push('/admin/reminder')
</script>

<style scoped>
.reminder-entry {
  position: fixed;
  right: 24px;
  bottom: 24px;
  z-index: 20;
}
</style>
