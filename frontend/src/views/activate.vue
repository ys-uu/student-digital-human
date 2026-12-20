<template>
  <div class="auth">
    <div class="blob blob-a"></div>
    <div class="blob blob-b"></div>

    <div class="panel">
      <div class="panel-head">
        <div class="mark">AI</div>
        <div>
          <h2>账号激活</h2>
          <p class="panel-sub">账号由管理员统一开通。首次使用请用学号/工号和初始密码激活，并设置新密码。</p>
        </div>
      </div>

      <el-form ref="formRef" :model="form" :rules="rules" label-position="top" @submit.prevent="handleActivate">
        <el-form-item label="学号 / 工号" prop="userNo">
          <el-input v-model="form.userNo" placeholder="请输入学号或工号" clearable size="large" />
        </el-form-item>
        <el-form-item label="初始密码" prop="initialPassword">
          <el-input v-model="form.initialPassword" type="password" show-password size="large"
                    placeholder="管理员分发的初始密码" />
        </el-form-item>
        <el-form-item label="新密码" prop="newPassword">
          <el-input v-model="form.newPassword" type="password" show-password size="large"
                    placeholder="8-20 位，激活后用于登录" />
        </el-form-item>
        <el-form-item label="确认新密码" prop="confirmPassword">
          <el-input v-model="form.confirmPassword" type="password" show-password size="large"
                    placeholder="再次输入新密码" />
        </el-form-item>
        <el-form-item label="手机号（选填，绑定后可用验证码登录）" prop="phone">
          <el-input v-model="form.phone" maxlength="11" size="large"
                    placeholder="不填可稍后在个人信息中绑定" />
        </el-form-item>
        <el-form-item v-if="form.phone" label="短信验证码" prop="smsCode">
          <div class="code-line">
            <el-input v-model="form.smsCode" maxlength="6" size="large" placeholder="6 位验证码" />
            <el-button :disabled="countdown > 0" size="large" @click="handleSendSms">
              {{ countdown > 0 ? countdown + 's 后重发' : '获取验证码' }}
            </el-button>
          </div>
        </el-form-item>
        <el-button type="primary" native-type="submit" class="full-btn" :loading="loading">激 活</el-button>
      </el-form>

      <div class="link-line">已完成激活？<el-link type="primary" :underline="false" @click="router.push('/login')">返回登录</el-link></div>
    </div>
  </div>
</template>

<script setup>
import { ref, reactive, onUnmounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { activateAccount, sendSmsCode } from '@/api/v1/auth'

const router = useRouter()
const formRef = ref(null)
const loading = ref(false)

const form = reactive({
  userNo: '',
  initialPassword: '',
  newPassword: '',
  confirmPassword: '',
  phone: '',
  smsCode: ''
})

const rules = {
  userNo: [{ required: true, message: '请输入学号或工号', trigger: 'blur' }],
  initialPassword: [{ required: true, message: '请输入初始密码', trigger: 'blur' }],
  newPassword: [
    { required: true, message: '请设置新密码', trigger: 'blur' },
    { min: 8, max: 20, message: '密码长度需为 8-20 位', trigger: 'blur' },
    {
      validator: (rule, value, callback) => {
        if (value && value === form.initialPassword) {
          callback(new Error('新密码不能与初始密码相同'))
        } else {
          callback()
        }
      },
      trigger: 'blur'
    }
  ],
  confirmPassword: [
    { required: true, message: '请再次输入新密码', trigger: 'blur' },
    {
      validator: (rule, value, callback) => {
        if (value !== form.newPassword) {
          callback(new Error('两次输入的新密码不一致'))
        } else {
          callback()
        }
      },
      trigger: 'blur'
    }
  ],
  phone: [
    {
      validator: (rule, value, callback) => {
        if (value && !/^1[3-9]\d{9}$/.test(value)) {
          callback(new Error('手机号格式不正确'))
        } else {
          callback()
        }
      },
      trigger: 'blur'
    }
  ],
  smsCode: [
    {
      validator: (rule, value, callback) => {
        if (form.phone && !value) {
          callback(new Error('请输入短信验证码'))
        } else {
          callback()
        }
      },
      trigger: 'blur'
    }
  ]
}

const countdown = ref(0)
let smsTimer = null

async function handleSendSms() {
  if (!/^1[3-9]\d{9}$/.test(form.phone)) {
    ElMessage.warning('请输入正确的手机号')
    return
  }
  const res = await sendSmsCode(form.phone)
  if (res.code === 200) {
    ElMessage.success('验证码已发送')
    countdown.value = 60
    smsTimer = setInterval(() => {
      countdown.value--
      if (countdown.value <= 0) {
        clearInterval(smsTimer)
      }
    }, 1000)
  } else {
    ElMessage.error(res.msg)
  }
}

async function handleActivate() {
  if (loading.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return
  loading.value = true
  try {
    const res = await activateAccount({
      userNo: form.userNo,
      initialPassword: form.initialPassword,
      newPassword: form.newPassword,
      phone: form.phone || '',
      smsCode: form.phone ? form.smsCode : ''
    })
    if (res.code === 200) {
      ElMessage.success('激活成功，请用新密码登录')
      router.push('/login')
    } else {
      ElMessage.error(res.msg || '激活失败')
    }
  } catch (error) {
    ElMessage.error(error.response?.data?.msg || '激活失败，请稍后再试')
  } finally {
    loading.value = false
  }
}

onUnmounted(() => {
  clearInterval(smsTimer)
})
</script>

<style scoped>
.auth {
  position: relative;
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: var(--space-6) var(--space-4);
  overflow: hidden;
  background: var(--bg);
  background-image: var(--bg-image);
  color: var(--text);
  font-family: "PingFang SC", "Microsoft YaHei", Inter, system-ui, sans-serif;
}
.blob { position: absolute; border-radius: 50%; filter: blur(90px); opacity: .5; pointer-events: none; }
.blob-a { width: 520px; height: 520px; top: -180px; left: -120px; background: var(--accent-soft); }
.blob-b { width: 420px; height: 420px; right: -140px; bottom: -160px; background: var(--accent-soft); }

.panel {
  position: relative;
  z-index: 2;
  width: min(460px, 100%);
  padding: 32px 34px 24px;
  border-radius: var(--radius);
  background: var(--surface);
  border: 1px solid var(--border);
  box-shadow: var(--shadow-hover);
  backdrop-filter: blur(14px);
}
.panel-head { display: flex; gap: 14px; align-items: flex-start; margin-bottom: 22px; }
.mark {
  flex: none;
  width: 46px;
  height: 46px;
  border-radius: 14px;
  display: grid;
  place-items: center;
  font-weight: 800;
  font-size: 14px;
  color: var(--color-surface);
  background: linear-gradient(135deg, var(--accent), var(--accent-2));
  box-shadow: var(--shadow);
}
.panel h2 { margin: 0 0 6px; font-size: var(--text-lg); color: var(--text-h); font-family: var(--font-head); }
.panel-sub { margin: 0; font-size: 12.5px; line-height: 1.7; color: var(--muted); }

:deep(.el-form-item) { margin-bottom: 14px; }
:deep(.el-form-item__label) { color: var(--muted); font-size: 12.5px; padding-bottom: 4px; }
:deep(.el-input__wrapper) { background: var(--surface-2); box-shadow: 0 0 0 1px var(--border) inset; border-radius: 11px; padding: 2px 13px; }
:deep(.el-input__wrapper.is-focus) { box-shadow: 0 0 0 1px var(--accent) inset, 0 0 0 3px var(--accent-soft); }
:deep(.el-input__inner) { color: var(--text); }

.full-btn {
  width: 100%;
  height: 46px;
  margin-top: 4px;
  border-radius: 11px;
  font-size: var(--text-md);
  letter-spacing: .14em;
  color: var(--color-surface);
  border: 0;
  background: linear-gradient(100deg, var(--accent), var(--accent-2));
  box-shadow: 0 12px 26px rgba(124, 92, 255, .22);
}
.full-btn:hover { filter: brightness(1.05); }

.code-line { display: flex; gap: 8px; width: 100%; }
.code-line .el-input { flex: 1; }

.link-line { margin-top: 14px; text-align: right; font-size: 12.5px; color: var(--muted); }

@media (max-width: 600px) {
  .panel { padding: 26px 20px 20px; }
}
</style>
