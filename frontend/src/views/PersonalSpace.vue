<template>
  <main class="card-page">
    <div class="card-content">
      <BackLink page-title="个人中心" />
      <header class="card-hero">
        <h1>个人中心</h1>
        <AccountAvatar :size="60" />
      </header>
      <section v-loading="loading" class="card-panel" aria-label="个人信息">
        <el-alert v-if="failed" title="个人信息加载失败" type="warning" :closable="false">
          <el-button link type="primary" @click="loadProfile">重试</el-button>
        </el-alert>
        <dl>
          <div><dt>姓名</dt><dd>{{ info.realName || info.nickname || '未设置' }}</dd></div>
          <div>
            <dt>{{ student ? '学号' : '工号' }}</dt>
            <dd>{{ number || '未设置' }}</dd>
          </div>
          <div>
            <dt>性别</dt>
            <dd>
              <el-radio-group v-model="gender" class="gender" aria-label="性别" :disabled="disabled" @change="saveGender">
                <el-radio :value="1">男</el-radio>
                <el-radio :value="2">女</el-radio>
              </el-radio-group>
            </dd>
          </div>
          <div>
            <dt>手机号</dt>
            <dd>
              <span v-if="bound">{{ maskedPhone }}</span>
              <el-button link type="primary" :disabled="disabled" @click="openPhone">
                {{ bound ? '修改' : '前往绑定' }}
              </el-button>
            </dd>
          </div>
          <div v-if="student || user.roleName === 'teacher'">
            <dt>登录密码</dt>
            <dd><el-button link type="primary" :disabled="disabled" @click="passwordOpen = true">修改密码</el-button></dd>
          </div>
        </dl>
      </section>
    </div>

    <el-dialog v-model="passwordOpen" title="修改密码" width="min(420px, 92vw)" destroy-on-close
      :show-close="!saving" :close-on-click-modal="false" :close-on-press-escape="!saving" @closed="resetPasswords">
      <el-form label-position="top" :disabled="saving" @submit.prevent="savePassword">
        <el-form-item label="原密码">
          <el-input v-model="oldPassword" type="password" show-password autocomplete="current-password" placeholder="请输入原密码" />
        </el-form-item>
        <el-form-item label="新密码">
          <el-input v-model="newPassword" type="password" show-password autocomplete="new-password" placeholder="请输入 8 至 20 位新密码" />
        </el-form-item>
        <el-form-item label="确认新密码">
          <el-input v-model="confirmation" type="password" show-password autocomplete="new-password" placeholder="请再次输入新密码" />
        </el-form-item>
        <div class="actions">
          <el-button @click="passwordOpen = false">取消</el-button>
          <el-button native-type="submit" type="primary" :loading="saving">确认修改</el-button>
        </div>
      </el-form>
    </el-dialog>

    <el-dialog v-model="visible" :title="bound ? '修改手机号' : '绑定手机号'" width="min(420px, 92vw)"
      :show-close="!pending" :close-on-click-modal="!pending" :close-on-press-escape="!pending" destroy-on-close>
      <el-form label-position="top" @submit.prevent="savePhone">
        <el-form-item :label="bound ? '新手机号' : '手机号'">
          <el-input v-model.trim="phone" type="tel" maxlength="11" :disabled="pending"
            placeholder="请输入 11 位手机号" autocomplete="tel" @input="smsCode = ''" />
        </el-form-item>
        <el-form-item label="短信验证码">
          <div class="code-row">
            <el-input v-model.trim="smsCode" inputmode="numeric" maxlength="6" :disabled="pending"
              placeholder="6 位验证码" autocomplete="one-time-code" />
            <el-button :disabled="pending || countdown > 0" :loading="sending" @click="sendCode">
              {{ countdown ? countdown + ' 秒后重发' : '获取验证码' }}
            </el-button>
          </div>
        </el-form-item>
        <div class="actions">
          <el-button :disabled="pending" @click="visible = false">取消</el-button>
          <el-button native-type="submit" type="primary" :disabled="sending" :loading="saving">
            {{ bound ? '确认修改' : '确认绑定' }}
          </el-button>
        </div>
      </el-form>
    </el-dialog>
  </main>
</template>

<script setup>
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { getMe, sendSmsCode, updateMe } from '@/api/v1/auth'
import { useUserStore } from '@/stores/user'
import BackLink from '@/components/BackLink.vue'
import AccountAvatar from '@/components/AccountAvatar.vue'

const user = useUserStore()
const info = ref(user.userInfo)
const gender = ref(null)
function readGender(value) {
  const n = Number(value)
  return n === 1 || n === 2 ? n : null
}
const student = computed(() => user.roleName === 'student')
const number = computed(() => (student.value ? info.value.studentProfile?.studentNo : info.value.teacherProfile?.teacherNo) || info.value.username)
const bound = computed(() => !!info.value.phone && info.value.phoneVerified === 1)
const maskedPhone = computed(() => info.value.phone.slice(0, 3) + '****' + info.value.phone.slice(-4))
const loading = ref(true)
const failed = ref(false)
const visible = ref(false)
const saving = ref(false)
const sending = ref(false)
const pending = computed(() => saving.value || sending.value)
const disabled = computed(() => loading.value || failed.value || pending.value)
const phone = ref('')
const smsCode = ref('')
const countdown = ref(0)
let timer

async function loadProfile() {
  loading.value = true
  try {
    const res = await getMe()
    failed.value = res.code !== 200 || !res.data
    if (!failed.value) {
      info.value = res.data
      gender.value = readGender(res.data.gender)
    }
  } catch {
    failed.value = true
  } finally {
    loading.value = false
  }
}

async function save(patch) {
  if (disabled.value) return false
  saving.value = true
  try {
    const res = await updateMe(patch)
    if (res.code !== 200 || !res.data) throw new Error(res.msg || '保存失败')
    let updated = res.data
    if (patch.gender && readGender(updated.gender) !== patch.gender) {
      const result = await getMe()
      if (result.code !== 200 || readGender(result.data?.gender) !== patch.gender) {
        throw new Error('性别未保存，请检查后端服务是否已更新')
      }
      updated = result.data
    }
    info.value = { ...info.value, ...updated }
    return true
  } catch (error) {
    ElMessage.error(error.response?.data?.msg || error.message || '保存失败，请重试')
    return false
  } finally {
    saving.value = false
  }
}

async function saveGender(value) {
  if (await save({ gender: value })) ElMessage.success('性别已保存')
  else gender.value = readGender(info.value.gender)
}

function openPhone() {
  phone.value = ''
  smsCode.value = ''
  visible.value = true
}

function validPhone() {
  if (!/^1[3-9]\d{9}$/.test(phone.value)) {
    ElMessage.warning('请输入正确的手机号')
    return false
  }
  if (bound.value && phone.value === info.value.phone) {
    ElMessage.warning('请输入新的手机号')
    return false
  }
  return true
}

async function sendCode() {
  if (pending.value || countdown.value || !validPhone()) return
  sending.value = true
  try {
    const res = await sendSmsCode(phone.value)
    if (res.code !== 200) throw new Error(res.msg || '发送失败')
    ElMessage.success('验证码已发送')
    countdown.value = 60
    timer = setInterval(() => {
      if (--countdown.value <= 0) clearInterval(timer)
    }, 1000)
  } catch (error) {
    ElMessage.error(error.response?.data?.msg || error.message || '验证码发送失败')
  } finally {
    sending.value = false
  }
}

const passwordOpen = ref(false)
const oldPassword = ref('')
const newPassword = ref('')
const confirmation = ref('')

function resetPasswords() {
  oldPassword.value = newPassword.value = confirmation.value = ''
}

async function savePassword() {
  if (pending.value) return
  if (!oldPassword.value) return ElMessage.warning('请输入原密码')
  const next = newPassword.value
  if (!next.trim() || next.length < 8 || next.length > 20) return ElMessage.warning('新密码需为 8 至 20 位，不能全为空格')
  if (next === oldPassword.value) return ElMessage.warning('新密码不能与原密码相同')
  if (next !== confirmation.value) return ElMessage.warning('两次输入的新密码不一致')
  saving.value = true
  try {
    const res = await updateMe({ oldPassword: oldPassword.value, newPassword: next })
    if (res.code !== 200) return ElMessage.error(res.msg || '修改密码失败')
    passwordOpen.value = false
    ElMessage.success('密码已修改，下次登录请使用新密码')
  } catch (error) {
    ElMessage.error(error.response?.data?.msg || '修改密码失败，请稍后重试')
  } finally {
    saving.value = false
  }
}

async function savePhone() {
  if (!validPhone()) return
  if (!/^\d{6}$/.test(smsCode.value)) return ElMessage.warning('请输入 6 位短信验证码')
  const message = bound.value ? '手机号已修改' : '手机号已绑定'
  if (await save({ phone: phone.value, smsCode: smsCode.value })) {
    visible.value = false
    ElMessage.success(message)
  }
}

onMounted(loadProfile)
onUnmounted(() => clearInterval(timer))
</script>

<style scoped>
.gender :deep(.el-radio__inner) { width: 16px; height: 16px; }
.gender :deep(.is-checked .el-radio__inner) {
  border: 2px solid var(--color-text-strong);
  background: var(--color-surface);
}
.gender :deep(.is-checked .el-radio__inner::after) {
  width: 8px; height: 8px; background: var(--color-text-strong);
  transform: translate(-50%, -50%) scale(1);
}
.gender :deep(.is-checked .el-radio__label) { color: var(--color-text-strong); font-weight: 700; }
.el-avatar { font-size: 26px; }
dl, dd { margin: 0; }
dl > div {
  display: flex;
  align-items: center;
  gap: 16px;
  padding: 16px clamp(16px, 4vw, 28px);
  min-height: 66px;
}
dl > div + div { border-top: 1px solid var(--border); }
dt { color: var(--muted); min-width: 5em; }
dd { display: flex; align-items: center; gap: 12px; flex-wrap: wrap; overflow-wrap: anywhere; }
.actions { display: flex; justify-content: flex-end; }
.code-row { display: flex; gap: 10px; width: 100%; }
.code-row .el-input { min-width: 0; }
</style>
