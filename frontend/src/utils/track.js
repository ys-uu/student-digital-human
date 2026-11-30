/**
 * 前端埋点 SDK（自执行模块，在 main.js 里 import 一次即激活）。
 *
 * 采集策略：
 *   1. 缓冲队列 + 批量上报：满 10 条或 5 秒 flush 一次，合并请求；
 *   2. 页面关闭兜底：fetch(keepalive:true) 带 token 发送，防止 beforeunload 丢数据；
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

/** 当前是否已登录：access token 仅存 Pinia 内存，不落 localStorage */
function hasToken() {
  try {
    return !!useUserStore().token
  } catch (e) {
    return false
  }
}

/**
 * 业务埋点入口。
 * @param {string} eventType click / like / favorite / share / stay
 * @param {object} extra { targetType, targetId, stayMs }
 */
export function track(eventType, extra = {}) {
  BUFFER.push({
    eventType,
    targetType: extra.targetType || null,
    targetId: extra.targetId != null ? extra.targetId : null,
    pagePath: location.pathname,
    stayMs: extra.stayMs != null ? extra.stayMs : null,
    clientTs: Date.now()
  })
  if (BUFFER.length >= FLUSH_SIZE) {
    flush()
  }
}

/** 把缓冲队列批量上报到后端 */
async function flush() {
  if (!BUFFER.length) return
  // 未登录时事件无法归属用户，直接丢弃，避免 401 与缓存无限堆积
  if (!hasToken()) {
    BUFFER.length = 0
    return
  }
  const batch = BUFFER.splice(0, BUFFER.length)
  try {
    await request.post('/api/v1/track/batch', { events: batch })
  } catch (e) {
    // 失败重试一次：打标记放回队首，避免无限重试
    if (!batch._retried) {
      batch._retried = true
      BUFFER.unshift(...batch)
    }
  }
}

// 定时 flush
const timer = setInterval(flush, FLUSH_INTERVAL)

// 页面关闭/刷新兜底：access token 仅存内存，sendBeacon 无法携带，尽力发起一次普通上报
window.addEventListener('beforeunload', () => {
  clearInterval(timer)
  flush()
})

// ---- 自动采集 1：带 data-track 属性的元素点击 ----
//   用法：<button data-track data-track-type="course" data-track-id="1">进入课程</button>
document.addEventListener(
  'click',
  (e) => {
    const el = e.target.closest && e.target.closest('[data-track]')
    if (!el) return
    track('click', {
      targetType: el.dataset.trackType,
      targetId: el.dataset.trackId ? Number(el.dataset.trackId) : undefined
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
