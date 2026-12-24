<template>
  <div class="persona-page">
    <!-- 左：实时预览（点表情可试听） -->
    <!-- 返回数字人陪伴：§7 内页必须能回到上级 -->
    <BackLink page-title="形象与情绪" class="dh-back" :to="backTarget" />

    <header class="card-hero">
      <div>
        <h1>形象与情绪</h1>
        <p>调整形象风格、声音与表情规则，保存后对所有新对话生效。</p>
      </div>
      <Icon name="spark" class="header-icon" aria-hidden="true" />
    </header>
    <section class="preview-panel">
      <div class="preview-stage" :style="{ background: currentStyle.color + '18' }">
        <img
          class="preview-img"
          :class="[`emo-${activeEmotion}`, { breathing: activeEmotion === 'idle' }]"
          :src="previewSrc"
          :alt="currentStyle.name"
        />
      </div>

      <div class="expr-tabs">
        <button
          v-for="e in EMOTIONS"
          :key="e.key"
          class="expr-btn"
          :class="{ active: activeEmotion === e.key }"
          type="button"
          @click="playEmotion(e.key)"
        >
          <span class="expr-icon">{{ e.icon }}</span>
          <span>{{ e.name }}</span>
        </button>
      </div>
      <p class="expr-desc">{{ currentEmotion.desc }}</p>

      <div class="preview-meta">
        <span class="meta-dot" :style="{ background: currentStyle.color }" />
        <strong>{{ form.configName || '学习伙伴' }}</strong>
        <span class="meta-style">{{ currentStyle.name }}</span>
      </div>
      <p class="preview-greeting">{{ greeting }}</p>
    </section>

    <!-- 右：配置表单 -->
    <section class="config-panel">
      <div class="key-panel">
        <div class="key-heading">
          <label for="deepseek-key">DeepSeek API Key</label>
          <el-tag size="small" :type="keySet ? 'success' : 'info'" role="status">
            {{ keySet ? '本页已设置' : '未设置' }}
          </el-tag>
        </div>
        <div class="key-controls">
          <el-input id="deepseek-key" v-model="keyDraft" type="password" show-password
            autocomplete="new-password" :maxlength="253" spellcheck="false"
            :placeholder="keySet ? '输入新密钥以替换' : '粘贴 sk- 开头的密钥'"
            @keyup.enter="applyKey" />
          <el-button type="primary" :disabled="!keyDraft.trim()" @click="applyKey">应用</el-button>
          <el-button :disabled="!keySet && !keyDraft" @click="removeKey">清除</el-button>
        </div>
        <p>仅在当前标签页使用，刷新或退出后清除。提问时由问答服务转发给 DeepSeek，费用由该密钥账户承担。</p>
      </div>

      <el-form :model="form" label-width="88px" label-position="left">
        <el-form-item label="配置名">
          <el-input v-model="form.configName" maxlength="20" placeholder="例如：高数小老师" />
        </el-form-item>

        <el-form-item label="形象风格">
          <div class="style-list">
            <div
              v-for="s in AVATAR_STYLES"
              :key="s.value"
              class="style-card"
              :class="{ active: form.avatarStyle === s.value }"
              :style="{ borderColor: form.avatarStyle === s.value ? s.color : 'var(--color-surface-3)' }"
              @click="selectStyle(s.value)"
            >
              <img :src="personaImage(s.value, 'thumb')" :alt="s.name" />
              <div class="style-name">{{ s.name }}</div>
              <div class="style-desc">{{ s.desc }}</div>
            </div>
          </div>
        </el-form-item>

        <!-- 音色 / 语气 / 语速 已移除：本期 AI 对话只做文字流式问答，
             不向模型投递音频，也不做 TTS 播放（TTS/ASR 属于 §4.1 二期），
             留着这三项只会让人误以为能配语音。后端字段保留但不再由界面提交。 -->

        <el-form-item label="学科风格">
          <el-select v-model="form.subjectStyle" style="width: 100%" clearable placeholder="不指定">
            <el-option v-for="s in SUBJECTS" :key="s.value" :label="s.label" :value="s.value" />
          </el-select>
        </el-form-item>

        <el-form-item label="情绪规则">
          <div class="rule-list">
            <div v-for="r in emotionRules" :key="r.key" class="rule-item">
              <span class="rule-icon">{{ r.icon }}</span>
              <div class="rule-body">
                <div class="rule-name">
                  {{ r.name }}
                  <el-switch v-model="form.emotions[r.key].enabled" size="small" />
                </div>
                <div class="rule-desc">{{ r.trigger }}</div>
              </div>
            </div>
          </div>
        </el-form-item>
      </el-form>

      <div class="actions">
        <el-button :loading="loading" @click="loadConfig">重新读取</el-button>
        <el-button type="primary" :loading="saving" @click="handleSave">保存为我的默认形象</el-button>
      </div>
    </section>
  </div>
</template>

<script setup>
import BackLink from '@/components/BackLink.vue'
import Icon from '@/components/Icon.vue'
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { backToConsole } from '@/utils/consoleNav'
import { ElMessage } from 'element-plus'
import { useUserStore } from '@/stores/user'
import { clearDeepSeekKey, getDeepSeekKey, setDeepSeekKey } from '@/utils/deepSeekKey'

import { getAvatarConfig, updateAvatarConfig } from '@/api/aiChatApi'
import {
  AVATAR_STYLES,
  EMOTIONS,
  holdMsOf,
  personaEmotionImage,
  personaImage,
  resolveStyle
} from '@/utils/persona'

// ---------- 字典 ----------
// VOICES / TONES 已随「音色 / 语气 / 语速」表单项一起移除：本期不做语音能力，
// 后端 avatar_config 里 voice_id / tone_style / speech_rate 三列保留但仍按默认值落库。

const SUBJECTS = [
  { value: 'math', label: '数学' },
  { value: 'english', label: '英语' },
  { value: 'programming', label: '编程' },
  { value: 'general', label: '通用' }
]

/** 情绪规则展示（只读展示触发条件，开关决定是否启用） */
const emotionRules = [
  { key: 'thinking', name: '思考', icon: '🤔', trigger: '用户发出问题后、回答首字到达前' },
  { key: 'happy', name: '开心', icon: '😊', trigger: '回答引用了课程知识库资料，或用户点了「有用」' },
  { key: 'shy', name: '害羞', icon: '😳', trigger: '用户连续点赞，数字人做出不好意思的反应' },
  { key: 'concerned', name: '关切', icon: '🥺', trigger: '用户点了「没用」，或提问里出现「不会 / 听不懂」' },
  { key: 'encouraging', name: '鼓劲', icon: '💪', trigger: '复习提醒到点、或达成连续学习天数' }
]

/** 默认 action_config：后端没有配置时用这份初始化 */
function defaultActionConfig() {
  const emotions = {}
  emotionRules.forEach((r) => {
    emotions[r.key] = { enabled: true, hold_ms: holdMsOf(null, r.key) }
  })
  return {
    default_gesture: 'wave',
    blink_ms: 4000,
    idle_after_ms: 30000,
    emotions
  }
}

// ---------- 状态 ----------
const loading = ref(false)
const saving = ref(false)
const greeting = ref('同学你好，我是你的学习伙伴，今天想在「作业辅导」上聊点什么？')
const currentEmotionKey = ref('idle')
const currentEmotion = computed(
  () => EMOTIONS.find((e) => e.key === currentEmotionKey.value) || EMOTIONS[0]
)

const route = useRoute()

// 从哪来，回哪去：
//   1) 从「数字人对话」页点形象进来的（?from=ai-chat）→ 回 /ai-chat，
//      并保留当时的会话与来源分组，用户改完形象能接着聊；
//   2) 其余情况（工作台「形象与情绪」入口）→ 回工作台并带回来源分组。
const cameFromChat = computed(() => route.query.from === 'ai-chat')

const account = useUserStore()
const accountId = computed(() => account.userInfo?.id || account.userInfo?.userId)
const keyDraft = ref('')
const keySet = computed(() => Boolean(getDeepSeekKey(accountId.value)))

function applyKey() {
  if (!accountId.value) return ElMessage.warning('请先登录')
  if (!setDeepSeekKey(accountId.value, keyDraft.value.trim())) {
    return ElMessage.warning('请检查密钥格式，应以 sk- 开头且不含空格')
  }
  keyDraft.value = ''
  ElMessage.success('密钥已应用，下一次提问时验证')
}

function removeKey() {
  keyDraft.value = ''
  clearDeepSeekKey()
  ElMessage.success('已清除本页密钥')
}

const backTarget = computed(() => {
  if (cameFromChat.value) {
    const query = {}
    if (route.query.group) query.group = route.query.group
    if (route.query.sessionId) query.sessionId = route.query.sessionId
    return { path: '/ai-chat', query }
  }
  return backToConsole({ role: 'student', route })
})


const form = reactive({
  configName: '学习伙伴',
  avatarStyle: 1,
  avatarImageUrl: '',
  // 语音相关字段不再出现在界面上，但提交时仍按默认值原样回传，
  // 避免把后端已有的配置覆盖成 null（后端列保留，等二期做 TTS 再接界面）。
  voiceId: 'female_warm',
  toneStyle: 1,
  speechRate: 1,
  subjectStyle: '',
  emotions: defaultActionConfig().emotions,
  actionConfig: defaultActionConfig()
})

const currentStyle = computed(
  () => AVATAR_STYLES.find((s) => s.value === resolveStyle(form.avatarStyle)) || AVATAR_STYLES[0]
)

/** 预览图：表情图优先，没有表情资源时退回风格主图 */
const previewSrc = computed(() =>
  personaEmotionImage(form.avatarStyle, currentEmotionKey.value) || personaImage(form.avatarStyle)
)

// ---------- 表情试听 ----------
let holdTimer = null
function playEmotion(key) {
  currentEmotionKey.value = key
  if (holdTimer) {
    clearTimeout(holdTimer)
    holdTimer = null
  }
  const hold = holdMsOf(form.actionConfig, key)
  if (hold > 0) {
    holdTimer = setTimeout(() => {
      currentEmotionKey.value = 'idle'
    }, hold)
  }
}

function selectStyle(value) {
  form.avatarStyle = value
  // 换风格时顺手播一次开心，让用户看到新形象的表情效果
  playEmotion('happy')
}

// ---------- 数据 ----------
async function loadConfig() {
  loading.value = true
  try {
    const res = await getAvatarConfig()
    if (res.code === 200 && res.data) {
      const d = res.data
      form.configName = d.configName || '学习伙伴'
      form.avatarStyle = resolveStyle(d.avatarStyle)
      form.avatarImageUrl = d.avatarImageUrl || ''
      // 语音字段界面已移除，但读回时仍保留后端已有值，保存时不至于被默认值覆盖
      form.voiceId = d.voiceId || 'female_warm'
      form.toneStyle = d.toneStyle || 1
      form.speechRate = Number(d.speechRate ?? 1)
      form.subjectStyle = d.subjectStyle || ''

      // 后端返回的 action_config 可能为空或结构不全，逐项兜底
      const ac = d.actionConfig && typeof d.actionConfig === 'object' ? d.actionConfig : {}
      const emotions = { ...defaultActionConfig().emotions }
      Object.keys(emotions).forEach((k) => {
        if (ac.emotions && ac.emotions[k]) {
          emotions[k] = { ...emotions[k], ...ac.emotions[k] }
        }
      })
      form.emotions = emotions
      form.actionConfig = { ...defaultActionConfig(), ...ac, emotions }
    }
  } catch (e) {
    ElMessage.error('读取数字人配置失败：' + (e.message || '网络异常'))
  } finally {
    loading.value = false
  }
}

async function handleSave() {
  if (!form.configName.trim()) {
    ElMessage.warning('请填写配置名')
    return
  }
  saving.value = true
  try {
    const payload = {
      configName: form.configName.trim(),
      avatarStyle: resolveStyle(form.avatarStyle),
      // 用生成器出的立绘时清空自定义图，避免旧的 URL 覆盖新风格
      avatarImageUrl: form.avatarImageUrl || null,
      voiceId: form.voiceId,
      toneStyle: form.toneStyle,
      speechRate: Number(form.speechRate),
      subjectStyle: form.subjectStyle || null,
      actionConfig: {
        ...form.actionConfig,
        emotions: form.emotions
      }
    }
    const res = await updateAvatarConfig(payload)
    if (res.code !== 200) throw new Error(res.msg || '保存失败')
    ElMessage.success('形象已保存，新对话会使用这个形象')
    playEmotion('happy')
    await loadConfig()
  } catch (e) {
    ElMessage.error(e.message || '保存失败')
  } finally {
    saving.value = false
  }
}

onMounted(loadConfig)
onBeforeUnmount(() => {
  if (holdTimer) clearTimeout(holdTimer)
})
</script>

<style scoped>

/* 返回按钮：横跨两栏，独占页面首行 */
.dh-back { grid-column: 1 / -1; justify-self: start; }

.persona-page {
  display: grid;
  grid-template-columns: 340px minmax(0, 1fr);
  grid-auto-rows: min-content;
  gap: var(--space-4);
  padding: var(--space-4);
  max-width: 1180px;
  margin: 0 auto;
  align-items: start;
}

/* ---------- 左：预览 ---------- */
.preview-panel {
  background: var(--color-surface);
  border-radius: 12px;
  box-shadow: 0 1px 4px rgba(0, 0, 0, 0.06);
  padding: var(--space-4);
  position: sticky;
  top: 16px;
}
.preview-stage {
  border-radius: 12px;
  padding: 16px;
  display: flex;
  justify-content: center;
  transition: background 0.3s;
}
.preview-img {
  width: 220px;
  height: 220px;
  transition: transform 0.35s ease;
}
/* 轻微的情绪动效：开心跳一下、思考歪头、关切低头、害羞抖一下 */
.emo-happy { transform: translateY(-6px) scale(1.03); }
.emo-thinking { transform: rotate(-5deg); }
.emo-concerned { transform: translateY(4px); }
.emo-shy { transform: scale(0.96); }
.emo-encouraging { transform: scale(1.05); }
.breathing { animation: breathe 3.2s ease-in-out infinite; }
@keyframes breathe {
  0%, 100% { transform: translateY(0) scale(1); }
  50% { transform: translateY(-3px) scale(1.012); }
}

.expr-tabs {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 8px;
  margin-top: var(--space-3);
}
.expr-btn {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 4px;
  padding: var(--space-2) 0;
  border: 1px solid var(--color-surface-3);
  border-radius: 8px;
  background: var(--color-surface);
  font-size: var(--text-sm);
  color: var(--color-text-secondary);
  cursor: pointer;
  transition: all 0.2s;
}
.expr-btn:hover { border-color: #c6d0f0; color: var(--color-text-strong); }
.expr-btn.active { border-color: #5f7fd6; color: #5f7fd6; background: #f2f5ff; }
.expr-icon { font-size: var(--text-md); }
.expr-desc { margin: 8px 0 0; font-size: var(--text-xs); color: var(--color-muted); text-align: center; }

.preview-meta {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 16px;
  font-size: var(--text-sm);
  color: var(--color-text-strong);
}
.meta-dot { width: 8px; height: 8px; border-radius: 50%; }
.meta-style { font-size: var(--text-xs); color: var(--color-muted); }
.preview-greeting { margin: 6px 0 0; font-size: var(--text-sm); color: var(--color-text-secondary); line-height: 1.6; }

/* ---------- 右：配置 ---------- */
.key-panel { padding-bottom: 16px; margin-bottom: 18px; border-bottom: 1px solid var(--el-border-color-lighter); }
.key-heading, .key-controls { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.key-heading { font-weight: 600; margin-bottom: 10px; }
.key-controls .el-input { flex: 1 1 200px; min-width: 0; }
.key-controls .el-button + .el-button { margin-left: 0; }
.key-panel p { margin: 8px 0 0; font-size: 12px; line-height: 1.65; color: var(--el-text-color-regular); }
.config-panel {
  background: var(--color-surface);
  border-radius: 12px;
  box-shadow: 0 1px 4px rgba(0, 0, 0, 0.06);
  padding: var(--space-4) 24px;
}

.style-list { display: grid; grid-template-columns: repeat(3, 1fr); gap: 10px; width: 100%; }
.style-card {
  border: 1px solid var(--color-surface-3);
  border-radius: 10px;
  padding: var(--space-2);
  cursor: pointer;
  transition: all 0.2s;
  text-align: center;
}
.style-card:hover { box-shadow: 0 2px 10px rgba(0, 0, 0, 0.07); }
.style-card.active { background: #fafbff; }
.style-card img { width: 56px; height: 56px; }
.style-name { font-size: var(--text-heading-sm); color: var(--color-text-strong); margin-top: 4px; }
.style-desc { font-size: 11px; color: var(--color-muted); line-height: 1.5; margin-top: 4px; }

.form-hint { font-size: var(--text-xs); color: var(--color-muted); line-height: 1.6; margin-top: 4px; }

.rule-list { display: grid; gap: 8px; width: 100%; }
.rule-item { display: flex; gap: 10px; align-items: flex-start; }
.rule-icon { font-size: var(--text-md); line-height: 1.4; }
.rule-body { flex: 1; }
.rule-name { font-size: var(--text-heading-sm); color: var(--color-text-strong); display: flex; align-items: center; gap: 8px; }
.rule-desc { font-size: var(--text-xs); color: var(--color-muted); line-height: 1.6; }

.actions {
  display: flex;
  justify-content: flex-end;
  gap: var(--space-2);
  padding-top: 16px;
  border-top: 1px solid var(--color-surface-3);
}

@media (max-width: 900px) {
  
/* 返回按钮：横跨两栏，独占页面首行 */

.persona-page { grid-template-columns: 1fr; }
  .preview-panel { position: static; }
}
</style>
