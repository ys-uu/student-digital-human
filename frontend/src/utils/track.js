/**
 * 前端埋点 SDK（自执行模块，在 main.js 里 import 一次即激活）。
 *
 * 采集策略：
 *   1. 缓冲队列 + 批量上报：满 10 条或 5 秒 flush 一次，合并请求；
 *   2. 页面隐藏时提前上报，关闭页面时尽力发送最后一批；
 *   3. 自动采集：带 data-track 属性的元素点击（捕获阶段，防 stopPropagation）+ 路由切换算停留；
 *   4. 业务埋点：组件里调 track('like', { targetType, targetId })。
 *
 * 单一入口原则：所有埋点都走本 SDK 的 track()，不要在业务里直接调 /track/batch。
 */
import request from './request'
import router from '@/router'
import { useUserStore } from '@/stores/user'

const BUFFER = []
const FLUSH_SIZE = 10
const FLUSH_INTERVAL = 5000
const MAX_BATCH = 100
let pendingFlush

function sessionId() {
  const bytes = crypto.getRandomValues(new Uint8Array(16))
  bytes[6] = (bytes[6] & 0x0f) | 0x40
  bytes[8] = (bytes[8] & 0x3f) | 0x80
  const hex = Array.from(bytes, (byte) => byte.toString(16).padStart(2, '0')).join('')
  return [hex.slice(0, 8), hex.slice(8, 12), hex.slice(12, 16), hex.slice(16, 20), hex.slice(20)].join('-')
}

// 每次完整加载应用生成会话 ID，业务事件和前端埋点共用它。
export const trackingSessionId = sessionId()

function getTrackingUser() {
  try {
    const user = useUserStore()
    return user.token ? user.userInfo?.id : null
  } catch {
    return null
  }
}

// ===== 【1.5 批量上报｜开始】 ===== 先把行为放进队列，满 10 条或每隔 5 秒发送，页面隐藏时也会尝试发送。
/**
 * 业务埋点入口。
 * @param {string} eventType click / like / favorite / share / stay
 * @param {object} extra { targetType, targetId, stayMs }
 */
export function track(eventType, extra = {}) {
  const userId = getTrackingUser()
  if (userId == null) return
  // 在行为触发时记录时间戳，批量发送时沿用原值。
  BUFFER.push({ userId, retried: false, event: {
    eventType,
    targetType: extra.targetType || null,
    targetId: extra.targetId != null ? extra.targetId : null,
    pagePath: location.pathname,
    stayMs: extra.stayMs != null ? extra.stayMs : null,
    clientTs: Date.now(),
    sessionId: trackingSessionId
  } })
  if (BUFFER.length >= FLUSH_SIZE) {
    flushTracking()
  }
}

export function flushTracking() {
  if (!pendingFlush) {
    pendingFlush = drainTracking().finally(() => { pendingFlush = null })
  }
  return pendingFlush
}

// 批次只发送当前登录用户的事件，每次最多 100 条。
async function drainTracking() {
  while (BUFFER.length) {
    const userId = getTrackingUser()
    const batch = BUFFER.splice(0, MAX_BATCH).filter((item) => item.userId === userId)
    if (!batch.length) continue
    try {
      const result = await request.post('/api/v1/track/batch', { events: batch.map((item) => item.event) })
      if (result.code !== 200) throw new Error(result.msg)
    } catch {
      if (getTrackingUser() !== userId) continue
      const retry = batch.filter((item) => !item.retried).map((item) => ({ ...item, retried: true }))
      BUFFER.unshift(...retry)
    }
  }
}

setInterval(flushTracking, FLUSH_INTERVAL)
document.addEventListener('visibilitychange', () => {
  if (document.hidden) queueMicrotask(flushTracking)
})
window.addEventListener('pagehide', () => queueMicrotask(flushTracking))
// ===== 【1.5 批量上报｜结束】 =====

// ---- 自动采集 1：带 data-track 属性的元素点击 ----
//   用法：<button data-track data-track-type="course" data-track-id="1">进入课程</button>
document.addEventListener(
  'click',
  (e) => {
    const el = e.target.closest && e.target.closest('[data-track]')
    if (!el) return
    track('click', {
      targetType: el.dataset.trackType,
      targetId: el.dataset.trackId || undefined
    })
  },
  true // 捕获阶段：避免被元素自身的 stopPropagation 拦截
)

// ---- 自动采集 2：路由切换算停留时长 ----
let enterTime = Date.now()
router.beforeEach(() => {
  const stay = Date.now() - enterTime
  if (stay > 500) {
    // 离开旧页面，记录旧页面的停留（此时 location.pathname 还是旧路径）
    track('stay', { stayMs: stay, pagePath: location.pathname })
  }
  enterTime = Date.now()
})

// 挂到 window，方便控制台手动触发演示：track('like', {targetType:'course',targetId:1})
window.track = track
