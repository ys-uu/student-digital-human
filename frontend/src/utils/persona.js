/**
 * 数字人形象资源：3 种风格 × 6 种表情。
 *
 * 资源由 scripts/draw_persona.py 生成，放在 src/assets/persona/{风格}/ 下：
 *   1 学识型  深色短发 + 西装领带 + 耳机
 *   2 活泼型  栗色空气刘海 + 黄色连帽衫
 *   3 沉稳型  短发 + 细框眼镜 + 藏青马甲
 *
 * 表情是「情绪状态」而非动画帧，由交互事件驱动（见 EMOTION_RULES）。
 */
import s1full from '@/assets/persona/1/full-512.png'
import s1circle from '@/assets/persona/1/circle-256.png'
import s1thumb from '@/assets/persona/1/thumb-96.png'
import s2full from '@/assets/persona/2/full-512.png'
import s2circle from '@/assets/persona/2/circle-256.png'
import s2thumb from '@/assets/persona/2/thumb-96.png'
import s3full from '@/assets/persona/3/full-512.png'
import s3circle from '@/assets/persona/3/circle-256.png'
import s3thumb from '@/assets/persona/3/thumb-96.png'

import s1idle from '@/assets/persona/1/expr/idle.png'
import s1thinking from '@/assets/persona/1/expr/thinking.png'
import s1happy from '@/assets/persona/1/expr/happy.png'
import s1shy from '@/assets/persona/1/expr/shy.png'
import s1concerned from '@/assets/persona/1/expr/concerned.png'
import s1encouraging from '@/assets/persona/1/expr/encouraging.png'

import s2idle from '@/assets/persona/2/expr/idle.png'
import s2thinking from '@/assets/persona/2/expr/thinking.png'
import s2happy from '@/assets/persona/2/expr/happy.png'
import s2shy from '@/assets/persona/2/expr/shy.png'
import s2concerned from '@/assets/persona/2/expr/concerned.png'
import s2encouraging from '@/assets/persona/2/expr/encouraging.png'

import s3idle from '@/assets/persona/3/expr/idle.png'
import s3thinking from '@/assets/persona/3/expr/thinking.png'
import s3happy from '@/assets/persona/3/expr/happy.png'
import s3shy from '@/assets/persona/3/expr/shy.png'
import s3concerned from '@/assets/persona/3/expr/concerned.png'
import s3encouraging from '@/assets/persona/3/expr/encouraging.png'

/** 形象风格字典，与接口 avatar_style 一一对应（1 学识型 / 2 活泼型 / 3 沉稳型） */
export const AVATAR_STYLES = [
  {
    value: 1,
    name: '学识型',
    desc: '深色短发、西装领带，专注严谨，适合数学与理工类答疑。',
    color: '#5f7fd6'
  },
  {
    value: 2,
    name: '活泼型',
    desc: '栗色空气刘海、连帽衫，语气轻快，适合日常陪伴与鼓励。',
    color: '#e8913c'
  },
  {
    value: 3,
    name: '沉稳型',
    desc: '短发配细框眼镜、藏青马甲，娓娓道来，适合语法与文理讲解。',
    color: '#2f5a7a'
  }
]

/** 情绪字典：key 与文案、图标、触发说明 */
export const EMOTIONS = [
  { key: 'idle', name: '平静', icon: '😌', desc: '默认状态，静止时轻微呼吸' },
  { key: 'thinking', name: '思考', icon: '🤔', desc: '用户提问后、首字返回前' },
  { key: 'happy', name: '开心', icon: '😊', desc: '回答命中知识库 / 用户点「有用」' },
  { key: 'shy', name: '害羞', icon: '😳', desc: '用户连续点赞' },
  { key: 'concerned', name: '关切', icon: '🥺', desc: '用户点「没用」或表达困惑' },
  { key: 'encouraging', name: '鼓劲', icon: '💪', desc: '复习到点 / 连续学习达成' }
]

/** 风格 → 各尺寸主图 */
const STYLE_ASSETS = {
  1: { full: s1full, circle: s1circle, thumb: s1thumb },
  2: { full: s2full, circle: s2circle, thumb: s2thumb },
  3: { full: s3full, circle: s3circle, thumb: s3thumb }
}

/** 风格 → 各表情图 */
const EMOTION_ASSETS = {
  1: { idle: s1idle, thinking: s1thinking, happy: s1happy, shy: s1shy, concerned: s1concerned, encouraging: s1encouraging },
  2: { idle: s2idle, thinking: s2thinking, happy: s2happy, shy: s2shy, concerned: s2concerned, encouraging: s2encouraging },
  3: { idle: s3idle, thinking: s3thinking, happy: s3happy, shy: s3shy, concerned: s3concerned, encouraging: s3encouraging }
}

/**
 * 取形象主图。
 * @param {number|string} style 风格 1/2/3
 * @param {'full'|'circle'|'thumb'} [size] 尺寸用途
 */
export function personaImage(style, size = 'full') {
  const key = Number(style) || 1
  return (STYLE_ASSETS[key] || STYLE_ASSETS[1])[size] || STYLE_ASSETS[1].full
}

/**
 * 取指定风格 + 表情的图。
 * @param {number|string} style 风格
 * @param {string} emotion 情绪 key，非法时回退 idle
 */
export function personaEmotionImage(style, emotion) {
  const key = Number(style) || 1
  const set = EMOTION_ASSETS[key] || EMOTION_ASSETS[1]
  return set[emotion] || set.idle
}

/**
 * 情绪规则：把「系统已有的事实信号」映射到表情。
 * 不引入人脸识别，只消费已有事件（提问、SSE 事件、反馈、学习连击），
 * 既可控又可解释，答辩时能说清每个表情为什么出现。
 */
export const EMOTION_RULES = {
  /** 用户发出问题、等首字 */
  thinking: () => 'thinking',
  /** 回答里带知识库引用 */
  citation: () => 'happy',
  /** 用户点「有用」 */
  liked: () => 'happy',
  /** 用户点「没用」 */
  disliked: () => 'concerned',
  /** 提问措辞体现困惑 */
  confusedText: (text) => /不会|听不懂|好难|不明白|不理解|搞不懂/.test(String(text || '')),
  /** 达成学习连击 */
  streak: () => 'encouraging'
}

/** 读默认形象风格：来自 avatar_config.avatarStyle，非法时回退 1 */
export function resolveStyle(style) {
  const n = Number(style)
  return [1, 2, 3].includes(n) ? n : 1
}

/** 默认情绪停留时长（毫秒），0 表示保持到下一次状态变化 */
export const EMOTION_HOLD_MS = {
  thinking: 0,
  happy: 1800,
  shy: 2200,
  concerned: 2600,
  encouraging: 2000,
  idle: 0
}

/**
 * 从 action_config.action_config.emotions 覆盖停留时长（后端可配）。
 * @param {object} actionConfig avatar_config.action_config
 */
export function holdMsOf(actionConfig, emotion) {
  const custom = actionConfig?.emotions?.[emotion]?.hold_ms
  if (typeof custom === 'number') return custom
  return EMOTION_HOLD_MS[emotion] ?? 2000
}