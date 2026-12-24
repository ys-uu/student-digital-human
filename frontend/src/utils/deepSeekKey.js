import { ref } from 'vue'

// Keep credentials outside Pinia, persistence plugins and avatar payloads.
let key = ''
const owner = ref('')

export function clearDeepSeekKey() {
  key = ''
  owner.value = ''
}

export function setDeepSeekKey(userId, value) {
  if (!userId || !/^sk-[A-Za-z0-9_-]{8,250}$/.test(value)) return false
  key = value
  owner.value = String(userId)
  return true
}

export function getDeepSeekKey(userId) {
  return userId && owner.value === String(userId) ? key : ''
}
