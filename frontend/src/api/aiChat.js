/**
 * 数字人 AI 流式对话请求封装（接口文档 17.5.1）
 *
 * 为什么不复用 utils/request.js 的 axios 实例：
 *   1. axios 在浏览器端基于 XHR，拿不到「逐块读取」能力，做不到真流式；
 *   2. 必须用 fetch + ReadableStream 才能边收边渲染。
 *
 * 为什么不用 EventSource：
 *   浏览器原生 EventSource 只支持 GET、且不能自定义请求头，
 *   而本接口是 POST + Authorization: Bearer，因此只能手写 SSE 解析。
 *
 * SSE 格式（规范 17.5.1）：
 *   event: start   data: {"messageId": 9101}
 *   event: delta   data: {"delta": "我们先看"}
 *   event: citation data: {"docId": 1101, "page": 23, "snippet": "..."}
 *   event: error   data: {"code": 3001, "msg": "..."}
 *   event: done    data: {"messageId": 9101, "promptTokens": 320, ...}
 */
import { currentTraceId, randomTraceId } from '@/utils/trace'
import { useUserStore } from '@/stores/user'
import { getDeepSeekKey } from '@/utils/deepSeekKey'

/** 解析单个 SSE 事件块，返回 { event, data } */
function parseBlock(block) {
  let event = 'message'
  const dataLines = []
  for (const line of block.split('\n')) {
    if (line.startsWith('event:')) {
      event = line.slice(6).trim()
    } else if (line.startsWith('data:')) {
      // 规范允许多行 data，需按行拼接（不含换行符）
      dataLines.push(line.slice(5).trimStart())
    }
  }
  if (!dataLines.length) return null
  const raw = dataLines.join('')
  try {
    return { event, data: JSON.parse(raw) }
  } catch (e) {
    // 单块解析失败不应中断整个流，跳过即可
    console.warn('[aiChat] 无法解析的 SSE 数据块，已跳过', raw)
    return null
  }
}

/**
 * 发起流式对话。
 *
 * @param {string|number} sessionId 会话 ID
 * @param {{content: string, msgType?: number, mediaUrl?: string|null, clientMsgId: string}} payload
 * @param {{
 *   token: string,
 *   onStart?: (d) => void,
 *   onDelta?: (text: string, d) => void,
 *   onCitation?: (d) => void,
 *   onDone?: (d) => void,
 *   onError?: (d) => void,
 *   signal?: AbortSignal
 * }} handlers
 * @returns {Promise<void>}
 */
export async function streamChat(sessionId, payload, handlers = {}) {
  const {
    token,
    onStart,
    onDelta,
    onCitation,
    onDone,
    onError,
    signal
  } = handlers

  const url = `/api/v1/ai/chat/sessions/${encodeURIComponent(sessionId)}/stream`
  const account = useUserStore()
  const apiKey = getDeepSeekKey(account.userInfo?.id || account.userInfo?.userId)
  const resp = await fetch(url, {
    redirect: 'error',
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      Authorization: 'Bearer ' + token,
      ...(apiKey ? { 'X-DeepSeek-Key': apiKey } : {}),
      // 链路追踪：与 utils/request.js 保持一致
      'X-Trace-Id': currentTraceId() || randomTraceId()
    },
    body: JSON.stringify({
      content: payload.content,
      msgType: payload.msgType ?? 1,
      mediaUrl: payload.mediaUrl ?? null,
      // 图片搜题（msgType=3）：服务端按 objectKey 直读 MinIO 取图，
      // 不依赖预签名 URL（URL 的 host 是浏览器视角，容器内连不上）
      ...(payload.objectKey ? { objectKey: payload.objectKey } : {}),
      clientMsgId: payload.clientMsgId
    }),
    signal
  })

  // HTTP 层失败（鉴权 / 参数校验 / 服务未启动）：此时不会有 SSE 事件流
  if (!resp.ok) {
    let msg = `请求失败 (HTTP ${resp.status})`
    try {
      const body = await resp.json()
      msg = body.detail || body.msg || msg
    } catch (e) {
      /* 响应不是 JSON，沿用默认文案 */
    }
    throw new Error(msg)
  }
  if (!resp.body) {
    throw new Error('当前浏览器不支持流式响应')
  }

  const reader = resp.body.getReader()
  const decoder = new TextDecoder('utf-8')
  // buffer 保存「尚未收完」的半包：SSE 事件可能被拆在两次 read 之间
  let buffer = ''

  try {
    while (true) {
      const { done, value } = await reader.read()
      if (done) break
      // stream: true 让 TextDecoder 保留跨块的多字节字符，避免中文被截断成乱码
      buffer += decoder.decode(value, { stream: true })

      let sepIndex = buffer.indexOf('\n\n')
      while (sepIndex !== -1) {
        const block = buffer.slice(0, sepIndex)
        buffer = buffer.slice(sepIndex + 2)
        sepIndex = buffer.indexOf('\n\n')
        // SSE 注释帧（以 : 开头）用于保活，直接忽略
        if (!block || block.startsWith(':')) continue

        const parsed = parseBlock(block)
        if (!parsed) continue
        const { event, data } = parsed

        if (event === 'start') onStart?.(data)
        else if (event === 'delta') onDelta?.(data.delta ?? '', data)
        else if (event === 'citation') onCitation?.(data)
        else if (event === 'error') onError?.(data)
        else if (event === 'done') onDone?.(data)
      }
    }
  } finally {
    // 主动释放连接，避免组件卸载后后台继续占用上游配额
    try {
      await reader.cancel()
    } catch (e) {
      /* 已关闭时忽略 */
    }
  }
}

/** 生成客户端幂等 ID：同一条消息重发不会在库里写两遍 */
export function newClientMsgId() {
  if (typeof crypto !== 'undefined' && crypto.randomUUID) {
    return crypto.randomUUID()
  }
  return 'cmid-' + Date.now().toString(36) + '-' + Math.random().toString(36).slice(2, 10)
}
