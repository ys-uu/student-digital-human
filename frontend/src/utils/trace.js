/**
 * 动作级 traceId（T08）
 *
 * 语义：**一次用户动作 = 一个 traceId**。一次「保存 / 提交」如果发了多个请求，
 * 这些请求应该共用同一个编号，管理员在「操作日志」里才能回答「这次点击整体成没成」。
 *
 * 三层边界（写错了比不做更糟）：
 *   1. 只包「一次提交 / 一次保存」。页面打开时的并行查询不要包，否则无关请求会被捆成一条；
 *   2. 支持嵌套与并发：内部用栈保存，而不是全局单值，并发动作不会互相覆盖；
 *   3. 异常路径也要出栈：统一走 withAction，或在 finally 里 endAction。
 *
 * 后端无需改动：TraceIdFilter 本来就会沿用请求头里合法的 X-Trace-Id。
 */

/** 当前动作栈，栈顶即本次动作的编号 */
const stack = []

/** 与后端 TraceContext.generate() 对齐：16 位十六进制 */
export function randomTraceId() {
  const bytes = new Uint8Array(8)
  if (typeof crypto !== 'undefined' && crypto.getRandomValues) {
    crypto.getRandomValues(bytes)
  } else {
    for (let i = 0; i < bytes.length; i += 1) {
      bytes[i] = Math.floor(Math.random() * 256)
    }
  }
  return Array.from(bytes, (b) => b.toString(16).padStart(2, '0')).join('')
}

/** 当前动作的编号；不在动作内时返回 null（此时拦截器会为每个请求单独生成） */
export function currentTraceId() {
  return stack.length ? stack[stack.length - 1] : null
}

/** 开始一次动作，返回本次编号；可传入已有编号用于续接 */
export function beginAction(traceId) {
  const id = traceId || randomTraceId()
  stack.push(id)
  return id
}

/** 结束一次动作（出栈，恢复到外层动作） */
export function endAction() {
  stack.pop()
}

/**
 * 在动作作用域内执行一段逻辑，结束后自动出栈。
 * 注意：必须 `await withAction(...)`，否则请求还没发出去栈就已经弹了。
 */
export async function withAction(fn) {
  beginAction()
  try {
    return await fn()
  } finally {
    endAction()
  }
}
