<template>
  <el-button :loading="busy" type="danger" plain :text="compact" @click="logout">退出登录</el-button>
</template>

<script setup>
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { useUserStore } from '@/stores/user'

defineProps({ compact: Boolean })
const busy = ref(false)
const user = useUserStore()
const router = useRouter()
async function logout() {
  if (busy.value) return
  busy.value = true
  try {
    await user.logout()
    await router.replace('/login')
  } finally {
    busy.value = false
  }
}
</script>
