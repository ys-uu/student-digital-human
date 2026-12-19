import request from '@/utils/request'

// 3.1 账号密码登录
export function loginByPassword(data) {
  return request.post('/api/v1/auth/login', data)
}

// 账号激活：学号/工号 + 初始密码，校验通过后设置新密码并可选绑定手机号
export function activateAccount(data) {
  return request.post('/api/v1/auth/activate', data)
}

// 发送短信验证码（60s 频控由后端控制）
export function sendSmsCode(phone) {
  return request.post('/api/v1/auth/sms/code', { phone })
}

// 手机号验证码登录（手机号必须已由账号绑定）
export function loginBySms(data) {
  return request.post('/api/v1/auth/sms/login', data)
}

// 3.2 刷新令牌：无请求体，refresh token 由 HttpOnly cookie 自动携带
// _isRefresh 标记供响应拦截器识别，刷新接口自身 401 时不再递归刷新
export function refreshToken() {
  return request.post('/api/v1/auth/refresh', null, { _isRefresh: true })
}

// 3.4 当前登录用户信息
export function getMe() {
  return request.get('/api/v1/auth/me')
}

// 3.3 退出登录
export function logout() {
  return request.post('/api/v1/auth/logout')
}

// 3.5 更新个人信息 / 修改密码
export function updateMe(data) {
  return request.patch('/api/v1/users/me', data)
}
