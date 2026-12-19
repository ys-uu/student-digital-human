import { h, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElButton, ElNotification } from 'element-plus'
import { getPendingSummary } from '@/api/v1/enrollment'
import { useUserStore } from '@/stores/user'
import { usePrivateSocket } from './usePrivateSocket'

export const pendingJoinCount = ref(0)
export const joinInboxRevision = ref(0)

export function useEnrollmentNotifications() {
  const user = useUserStore()
  const router = useRouter()
  const seen = new Set()
  let activeTeacher = null
  let notification
  let timer
  let refreshVersion = 0

  function popup(id) {
    if (seen.has(id)) return
    seen.add(id)
    if (seen.size > 100) seen.delete(seen.values().next().value)
    notification?.close()
    const inInbox = router.currentRoute.value.name === 'teacher-enrollment'
    notification = ElNotification({
      title: '有待审批的入班申请',
      type: 'info',
      duration: 7000,
      message: inInbox ? '可在当前列表处理申请。' : h(ElButton, {
        link: true,
        type: 'primary',
        onClick: () => {
          notification?.close()
          router.push({ name: 'teacher-enrollment' })
        }
      }, () => '查看申请')
    })
  }

  async function refresh() {
    if (!activeTeacher) return
    const version = ++refreshVersion
    try {
      const { count, latestId } = await getPendingSummary()
      if (version !== refreshVersion) return
      pendingJoinCount.value = count
      if (latestId) popup(latestId)
      else notification?.close()
    } catch {
      // WebSocket、返回页面和定时刷新都会继续补拉。
    }
  }

  const socket = usePrivateSocket({
    onNotify(data) {
      if (!activeTeacher || data?.kind !== 'class_join_requested') return
      popup(data.requestId)
      joinInboxRevision.value++
    }
  })

  watch(() => user.token && user.roleName === 'teacher' ? user.userInfo.id : null, (id) => {
    refreshVersion++
    activeTeacher = id
    pendingJoinCount.value = 0
    seen.clear()
    notification?.close()
    if (id) refresh()
  }, { immediate: true })

  watch(socket.status, (status) => {
    if (status === 'live') refresh()
  })
  watch(joinInboxRevision, refresh)

  function refreshWhenVisible() {
    if (!document.hidden) refresh()
  }

  onMounted(() => {
    timer = window.setInterval(refreshWhenVisible, 30000)
    document.addEventListener('visibilitychange', refreshWhenVisible)
  })
  onUnmounted(() => {
    window.clearInterval(timer)
    document.removeEventListener('visibilitychange', refreshWhenVisible)
    notification?.close()
  })
}
