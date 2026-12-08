<script setup>
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { roleHome } from '@/router'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore(), router = useRouter(), route = useRoute()
const mode = ref('login')
const form = reactive({ phone: '', password: '', name: '', confirmPassword: '' })
const error = ref(''), loading = ref(false), showPassword = ref(false)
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
        <div class="brand light"><span class="brand-icon">医</span><div><b>云诊方</b><small>MEDICINE PLATFORM</small></div></div>
        <div class="story-copy"><p class="kicker">智慧医疗在线服务</p><h1>让每一次问诊，<br />都有迹可循。</h1><p>从在线问诊到电子处方审核，连接患者、医生与药师，形成清晰、安全、可追溯的服务闭环。</p></div>
        <div class="flow"><span>在线问诊</span><i></i><span>电子处方</span><i></i><span>药师审核</span></div>
      </div>
    </section>
    <section class="login-form-side">
      <div class="login-card">
        <div class="auth-tabs" role="tablist"><button type="button" :class="{ active: mode === 'login' }" @click="switchMode('login')">账号登录</button><button type="button" :class="{ active: mode === 'register' }" @click="switchMode('register')">患者注册</button></div>
        <p class="kicker green">{{ mode === 'login' ? '账号登录' : '新用户注册' }}</p><h2>{{ mode === 'login' ? '欢迎回来' : '创建患者账号' }}</h2><p class="subtle">{{ mode === 'login' ? '请输入系统手机号和密码' : '注册成功后将自动登录患者工作台' }}</p>
        <form @submit.prevent="submit">
          <label v-if="mode === 'register'">姓名<input v-model.trim="form.name" maxlength="50" autocomplete="name" placeholder="请输入真实姓名" /></label>
          <label>手机号<input v-model.trim="form.phone" inputmode="numeric" maxlength="11" autocomplete="username" placeholder="请输入 11 位手机号" /></label>
          <label>密码<div class="password-field"><input v-model="form.password" :type="showPassword ? 'text' : 'password'" autocomplete="current-password" placeholder="请输入密码" /><button type="button" @click="showPassword = !showPassword">{{ showPassword ? '隐藏' : '显示' }}</button></div></label>
          <label v-if="mode === 'register'">确认密码<input v-model="form.confirmPassword" type="password" autocomplete="new-password" placeholder="请再次输入密码" /></label>
          <p v-if="error" class="form-error" role="alert">{{ error }}</p>
          <button class="primary-button wide" :disabled="loading">{{ loading ? '正在处理…' : mode === 'login' ? '登录' : '注册并登录' }}</button>
        </form>
        <p v-if="mode === 'register'" class="role-explain"><b>为什么只能注册患者？</b><span>患者可以自助注册；医生、药师由管理员审核创建，管理员账号只能由系统初始化，防止用户自行获取高权限。</span></p>
        <div v-if="mode === 'login'" class="demo-accounts"><p>开发环境账号 · 密码均为 123456</p><div><button v-for="item in accounts" :key="item[1]" @click="fill(item[1])"><b>{{ item[0] }}</b><span>{{ item[1] }}</span></button></div></div>
        <p class="security-note">登录信息仅保存在当前浏览器会话，关闭页面后自动清除。</p>
      </div>
    </section>
  </main>
</template>
