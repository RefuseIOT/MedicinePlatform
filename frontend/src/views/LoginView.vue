<script setup>
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { roleHome } from '@/router'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore(), router = useRouter(), route = useRoute()
const mode = ref('login')
const form = reactive({ phone: '', password: '', name: '', confirmPassword: '' })
const error = ref(''), loading = ref(false), showPassword = ref(false)
const isDev = import.meta.env.DEV
const accounts = [
  ['患者', '13800138001'], ['医生', '13800138002'], ['药师', '13800138003'], ['管理员', '13800138004'],
]
function fill(phone) { form.phone = phone; form.password = '123456'; error.value = '' }
function switchMode(nextMode) {
  mode.value = nextMode
  error.value = ''
  form.confirmPassword = ''
}
async function submit() {
  error.value = ''
  if (!/^1\d{10}$/.test(form.phone)) return (error.value = '请输入 11 位手机号')
  if (form.password.length < 6) return (error.value = '密码至少需要 6 位')
  if (mode.value === 'register' && !form.name.trim()) return (error.value = '请输入姓名')
  if (mode.value === 'register' && form.password !== form.confirmPassword) return (error.value = '两次输入的密码不一致')
  loading.value = true
  try {
    if (mode.value === 'register') await auth.register({ phone: form.phone, password: form.password, name: form.name.trim() })
    else await auth.login(form.phone, form.password)
    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : roleHome[auth.user.role]
    await router.replace(redirect || '/login')
  } catch (e) {
    if (mode.value === 'login' && e.status === 401) error.value = '手机号或密码错误；还没有账号可点击“患者注册”'
    else if (mode.value === 'register' && e.status === 409) error.value = '该手机号已经注册，请直接登录'
    else error.value = e.message
  } finally { loading.value = false }
}
</script>

<template>
  <main class="login-page">
    <section class="login-story">
      <div class="story-inner">
        <div class="brand light"><span class="brand-mark">医</span><div><b>云诊方</b><small>MEDICINE PLATFORM</small></div></div>

        <div class="story-copy">
          <p class="eyebrow" style="color:#b9c1ff">智慧医疗 · 在线问诊与处方流转</p>
          <h1>问诊、开方、审方<br />一条链路走完。</h1>
          <p>患者选医生发起问诊，医生在线开具处方，药师审核核销。每一步都有状态、有人、有时间，出了问题能追溯。</p>
        </div>

        <div class="flow"><span>在线问诊</span><i></i><span>电子处方</span><i></i><span>药师审核</span><i></i><span>核销发药</span></div>
      </div>
    </section>

    <section class="login-form-side">
      <div class="login-card">
        <div class="auth-tabs" role="tablist">
          <button type="button" :class="{ active: mode === 'login' }" @click="switchMode('login')">账号登录</button>
          <button type="button" :class="{ active: mode === 'register' }" @click="switchMode('register')">患者注册</button>
        </div>

        <p class="eyebrow">{{ mode === 'login' ? 'SIGN IN' : 'REGISTER' }}</p>
        <h2>{{ mode === 'login' ? '欢迎回来' : '创建患者账号' }}</h2>
        <p class="subtle">{{ mode === 'login' ? '使用系统手机号和密码登录' : '注册成功后自动登录' }}</p>

        <form @submit.prevent="submit">
          <label v-if="mode === 'register'">姓名<input v-model.trim="form.name" maxlength="50" autocomplete="name" placeholder="请输入真实姓名" /></label>
          <label>手机号<input v-model.trim="form.phone" inputmode="numeric" maxlength="11" autocomplete="username" placeholder="11 位手机号" /></label>
          <label>密码<div class="password-field"><input v-model="form.password" :type="showPassword ? 'text' : 'password'" autocomplete="current-password" placeholder="请输入密码" /><button type="button" @click="showPassword = !showPassword">{{ showPassword ? '隐藏' : '显示' }}</button></div></label>
          <label v-if="mode === 'register'">确认密码<input v-model="form.confirmPassword" type="password" autocomplete="new-password" placeholder="请再次输入密码" /></label>
          <p v-if="error" class="form-error" role="alert">{{ error }}</p>
          <button class="btn btn-primary btn-block" style="height:46px" :disabled="loading">{{ loading ? '正在处理…' : mode === 'login' ? '登录' : '注册并登录' }}</button>
        </form>

        <p v-if="mode === 'register'" class="role-explain"><b>为什么只能注册患者？</b><span>患者可自助注册；医生、药师由管理员创建，管理员账号由系统初始化，避免用户自行获取高权限。</span></p>

        <div v-if="mode === 'login' && isDev" class="demo-accounts">
          <p>开发账号 · 密码 123456</p>
          <div>
            <button v-for="item in accounts" :key="item[1]" @click="fill(item[1])"><b>{{ item[0] }}</b><span>{{ item[1] }}</span></button>
          </div>
        </div>
        <p class="security-note">登录态仅保存在当前标签页，关闭页面即失效。</p>
      </div>
    </section>
  </main>
</template>
