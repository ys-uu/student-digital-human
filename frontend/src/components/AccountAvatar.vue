<template>
  <el-avatar :size="size" :src="user.userInfo.avatarUrl || undefined" aria-hidden="true">
    {{ initial }}
  </el-avatar>
</template>

<script setup>
import { computed } from 'vue'
import { useUserStore } from '@/stores/user'
defineProps({ size: Number })
const user = useUserStore()
const initial = computed(() => String(user.userInfo.realName || user.userInfo.nickname || user.userInfo.username || '我').slice(0, 1))
</script>

<style scoped>
.el-avatar { flex: none; background: var(--color-primary); color: white; font-weight: 700; }
</style>
