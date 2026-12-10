import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { authApi } from '@/services/api'

const SESSION_KEY = 'medicine-platform-session'

function readSession() {
  try {
    return JSON.parse(sessionStorage.getItem(SESSION_KEY)) ?? { token: '', user: null }
  } catch {
    sessionStorage.removeItem(SESSION_KEY)
    return { token: '', user: null }
  }
}

export const useAuthStore = defineStore('auth', () => {
  const initial = readSession()
  const token = ref(initial.token)
  const user = ref(initial.user)
  const ready = ref(false)
  const isLoggedIn = computed(() => Boolean(token.value && user.value))

  function persist() {
    if (token.value && user.value) sessionStorage.setItem(SESSION_KEY, JSON.stringify({ token: token.value, user: user.value }))
    else sessionStorage.removeItem(SESSION_KEY)
  }

  async function login(phone, password) {
    const data = await authApi.login({ phone, password })
    token.value = data.token
    user.value = data.user
    persist()
  }

  async function register({ phone, password, name }) {
    await authApi.register({ phone, password, name })
    await login(phone, password)
  }

  async function restore() {
    if (!token.value) return (ready.value = true)
    try {
      user.value = await authApi.me()
      persist()
    } catch {
      clear()
    } finally {
      ready.value = true
    }
  }

  async function logout() {
    try {
      if (token.value) await authApi.logout()
    } catch {
      // 服务端注销失败（网络/401）不能阻止本地退出：清掉会话后由调用方跳登录页。
    } finally {
      clear()
    }
  }

  function clear() {
    token.value = ''
    user.value = null
    sessionStorage.removeItem(SESSION_KEY)
  }

  return { token, user, ready, isLoggedIn, login, register, restore, logout, clear }
})
