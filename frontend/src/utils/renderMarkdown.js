/**
 * AI 回答的 Markdown + LaTeX 渲染。
 *
 * 为什么单独抽出来：
 *   对话页（ai-chat）和快捷提问页都会渲染数字人回答，
 *   早期在组件里手写正则，覆盖不全——LaTeX 公式（$...$）、表格、
 *   引用块都会原样漏出来。这里改用 marked + KaTeX 做完整渲染。
 *
 * 安全：
 *   marked 默认允许原始 HTML，而模型输出不可信，因此渲染前先转义
 *   尖括号，只保留 Markdown 语法能生成的标签。
 */
import katex from 'katex'
import { marked } from 'marked'

// 行内公式 $...$（不跨行、不匹配 $$）与块级公式 $$...$$
const INLINE_MATH = /\$([^$\n]+?)\$/g
const BLOCK_MATH = /\$\$([\s\S]+?)\$\$/g

/** 把 HTML 特殊字符转义，防止模型输出里的标签被执行 */
function escapeHtml(text) {
  return String(text)
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
}

/** 用 KaTeX 渲染一段公式，失败时退回原文并标红提示 */
function renderMath(expr, displayMode) {
  try {
    return katex.renderToString(expr.trim(), {
      displayMode,
      throwOnError: false,
      strict: false,
      output: 'html'
    })
  } catch (e) {
    console.warn('[renderMarkdown] 公式渲染失败', e)
    return `<code class="math-error">${escapeHtml(expr)}</code>`
  }
}

marked.setOptions({
  gfm: true,          // 支持表格、删除线、任务列表
  breaks: true,       // 单个换行也当换行（符合聊天场景直觉）
  headerIds: false,
  mangle: false
})

/**
 * 渲染 AI 回答为 HTML。
 *
 * @param {string} text     模型输出的原始文本
 * @param {boolean} streaming 是否正在流式输出（是则追加光标）
 * @returns {string} HTML 字符串
 */
export function renderMarkdown(text, streaming = false) {
  const src = String(text ?? '')
  if (!src) {
    return streaming ? '<span class="cursor">▍</span>' : ''
  }

  // 1. 先把公式抠出来占位，避免 Markdown 解析器破坏 _ ^ \ 等符号
  const maths = []
  let work = src

  work = work.replace(BLOCK_MATH, (_, expr) => {
    maths.push(renderMath(expr, true))
    return `\u0000MATH${maths.length - 1}\u0000`
  })
  work = work.replace(INLINE_MATH, (_, expr) => {
    maths.push(renderMath(expr, false))
    return `\u0000MATH${maths.length - 1}\u0000`
  })

  // 2. 转义原始 HTML，再交给 marked 解析
  const escaped = escapeHtml(work)
  let html = marked.parse(escaped)
  if (typeof html !== 'string') {
    // marked 少数版本返回 Promise，这里做兼容
    html = String(html)
  }

  // 3. 还原公式
  html = html.replace(/\u0000MATH(\d+)\u0000/g, (_, i) => maths[Number(i)])

  // 4. 流式输出时追加光标
  return streaming ? html + '<span class="cursor">▍</span>' : html
}