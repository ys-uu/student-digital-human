<template>
  <ConsoleLayout v-if="$route.matched.length && !$route.meta.public" />
  <RouterView v-else />
</template>

<script setup>
import ConsoleLayout from '@/components/ConsoleLayout.vue'
import { watch } from 'vue'
import { useUserStore } from '@/stores/user'
import { usePrivateSocket } from '@/composables/usePrivateSocket'
import { useEnrollmentNotifications } from '@/composables/useEnrollmentNotifications'

const userStore = useUserStore()
const { connect, disconnect } = usePrivateSocket()
useEnrollmentNotifications()

watch(
  () => userStore.token,
  (token) => {
    if (token) connect()
    else disconnect()
  },
  { immediate: true }
)
</script>
