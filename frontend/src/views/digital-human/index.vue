<template>
  <div class="persona-page">
    <!-- 左：实时预览（点表情可试听） -->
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
      <h3 class="panel-title">形象与情绪</h3>
      <p class="panel-sub">调整形象风格、声音与表情规则，保存后对所有新对话生效（接口 5.2）。</p>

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
              :style="{ borderColor: form.avatarStyle === s.value ? s.color : '#ebeef5' }"
              @click="selectStyle(s.value)"
            >
              <img :src="personaImage(s.value, 'thumb')" :alt="s.name" />
              <div class="style-name">{{ s.name }}</div>
              <div class="style-desc">{{ s.desc }}</div>
            </div>
          </div>
        </el-form-item>

        <el-form-item label="音色">
          <el-select v-model="form.voiceId" style="width: 100%">
            <el-option v-for="v in VOICES" :key="v.value" :label="v.label" :value="v.value" />
          </el-select>
          <div class="form-hint">{{ currentVoice.desc }}</div>
        </el-form-item>

        <el-form-item label="语气">
          <el-radio-group v-model="form.toneStyle">
            <el-radio-button v-for="t in TONES" :key="t.value" :value="t.value">{{ t.label }}</el-radio-button>
          </el-radio-group>
        </el-form-item>

        <el-form-item label="语速">
          <div class="rate-row">
            <el-slider
              v-model="form.speechRate"
              :min="0.5"
              :max="2"
              :step="0.1"
              :format-tooltip="(v) => `${v.toFixed(1)}x`"
            />
            <span class="rate-value">{{ Number(form.speechRate).toFixed(1) }}x</span>
          </div>
          <div class="form-hint">0.5x 稳而清晰，1.0x 自然，2.0x 快速回放式讲解。</div>
        </el-form-item>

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
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'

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
const VOICES = [
  { value: 'female_warm', label: '温柔女声', desc: '默认音色，语速平稳，适合长时间陪伴讲解。' },
  { value: 'female_bright', label: '清亮女声', desc: '音调略高，更有活力，适合鼓励式反馈。' },
  { value: 'male_steady', label: '沉稳男声', desc: '低沉清晰，适合公式推导与严谨讲解。' },
  { value: 'male_young', label: '年轻男声', desc: '语气轻快，接近同龄学长的口吻。' }
]

const TONES = [
  { value: 1, label: '温和' },
  { value: 2, label: '幽默' },
  { value: 3, label: '严谨' }
]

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

const form = reactive({
  configName: '学习伙伴',
  avatarStyle: 1,
  avatarImageUrl: '',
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
const currentVoice = computed(
  () => VOICES.find((v) => v.value === form.voiceId) || VOICES[0]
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
      form.voiceId = VOICES.some((v) => v.value === d.voiceId) ? d.voiceId : 'female_warm'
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
.persona-page {
  display: grid;
  grid-template-columns: 340px minmax(0, 1fr);
  gap: 20px;
  padding: 20px;
  max-width: 1180px;
  margin: 0 auto;
  align-items: start;
}

/* ---------- 左：预览 ---------- */
.preview-panel {
  background: #fff;
  border-radius: 12px;
  box-shadow: 0 1px 4px rgba(0, 0, 0, 0.06);
  padding: 18px;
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
  margin-top: 14px;
}
.expr-btn {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 4px;
  padding: 7px 0;
  border: 1px solid #ebeef5;
  border-radius: 8px;
  background: #fff;
  font-size: 13px;
  color: #606266;
  cursor: pointer;
  transition: all 0.2s;
}
.expr-btn:hover { border-color: #c6d0f0; color: #303133; }
.expr-btn.active { border-color: #5f7fd6; color: #5f7fd6; background: #f2f5ff; }
.expr-icon { font-size: 15px; }
.expr-desc { margin: 8px 0 0; font-size: 12px; color: #909399; text-align: center; }

.preview-meta {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 16px;
  font-size: 14px;
  color: #303133;
}
.meta-dot { width: 8px; height: 8px; border-radius: 50%; }
.meta-style { font-size: 12px; color: #909399; }
.preview-greeting { margin: 6px 0 0; font-size: 13px; color: #606266; line-height: 1.6; }

/* ---------- 右：配置 ---------- */
.config-panel {
  background: #fff;
  border-radius: 12px;
  box-shadow: 0 1px 4px rgba(0, 0, 0, 0.06);
  padding: 22px 24px;
}
.panel-title { margin: 0; font-size: 17px; color: #303133; }
.panel-sub { margin: 6px 0 20px; font-size: 13px; color: #909399; }

.style-list { display: grid; grid-template-columns: repeat(3, 1fr); gap: 10px; width: 100%; }
.style-card {
  border: 1px solid #ebeef5;
  border-radius: 10px;
  padding: 10px;
  cursor: pointer;
  transition: all 0.2s;
  text-align: center;
}
.style-card:hover { box-shadow: 0 2px 10px rgba(0, 0, 0, 0.07); }
.style-card.active { background: #fafbff; }
.style-card img { width: 56px; height: 56px; }
.style-name { font-size: 13px; color: #303133; margin-top: 4px; }
.style-desc { font-size: 11px; color: #a8abb2; line-height: 1.5; margin-top: 4px; }

.rate-row { display: flex; align-items: center; gap: 14px; width: 100%; }
.rate-row :deep(.el-slider) { flex: 1; }
.rate-value { font-size: 13px; color: #606266; width: 40px; }

.form-hint { font-size: 12px; color: #a8abb2; line-height: 1.6; margin-top: 4px; }

.rule-list { display: grid; gap: 8px; width: 100%; }
.rule-item { display: flex; gap: 10px; align-items: flex-start; }
.rule-icon { font-size: 17px; line-height: 1.4; }
.rule-body { flex: 1; }
.rule-name { font-size: 13px; color: #303133; display: flex; align-items: center; gap: 8px; }
.rule-desc { font-size: 12px; color: #909399; line-height: 1.6; }

.actions {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
  padding-top: 16px;
  border-top: 1px solid #f0f2f5;
}

@media (max-width: 900px) {
  .persona-page { grid-template-columns: 1fr; }
  .preview-panel { position: static; }
}
</style>