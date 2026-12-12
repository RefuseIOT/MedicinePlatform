<script setup>
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { LockOutlined, MobileOutlined, UserOutlined } from '@ant-design/icons-vue'
import { message } from 'ant-design-vue'
import { roleHome } from '@/router'
import { authApi } from '@/services/api'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const router = useRouter()
const route = useRoute()

const mode = ref('login')
const loading = ref(false)
const error = ref('')
const formRef = ref()
const form = reactive({ phone: '', password: '', name: '', confirmPassword: '' })
const isDev = import.meta.env.DEV

const forgotOpen = ref(false)
const forgotLoading = ref(false)
const forgotError = ref('')
const forgotFormRef = ref()
const forgotForm = reactive({ phone: '', newPassword: '', confirmPassword: '' })

const accounts = [
  ['患者', '13800138001'],
  ['医生', '13800138002'],
  ['药师', '13800138003'],
  ['管理员', '13800138004'],
]

const rules = {
  phone: [
    { required: true, message: '请输入手机号', trigger: 'blur' },
    { pattern: /^1\d{10}$/, message: '请输入 11 位手机号', trigger: 'blur' },
  ],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { min: 6, message: '密码至少需要 6 位', trigger: 'blur' },
  ],
  name: [{ required: true, message: '请输入姓名', trigger: 'blur' }],
  confirmPassword: [
    { required: true, message: '请再次输入密码', trigger: 'blur' },
    {
      validator: (_rule, value) =>
        value === form.password ? Promise.resolve() : Promise.reject(new Error('两次输入的密码不一致')),
      trigger: 'blur',
    },
  ],
}

function fill(phone) {
  form.phone = phone
  form.password = '123456'
  error.value = ''
  formRef.value?.clearValidate()
}

function switchMode(next) {
  mode.value = next
  error.value = ''
  form.confirmPassword = ''
  formRef.value?.clearValidate()
}

const forgotRules = {
  phone: [
    { required: true, message: '请输入手机号', trigger: 'blur' },
    { pattern: /^1[3-9]\d{9}$/, message: '请输入 11 位手机号', trigger: 'blur' },
  ],
  newPassword: [
    { required: true, message: '请输入新密码', trigger: 'blur' },
    { min: 6, max: 64, message: '密码长度需在 6~64 位之间', trigger: 'blur' },
  ],
  confirmPassword: [
    { required: true, message: '请再次输入新密码', trigger: 'blur' },
    {
      validator: (_rule, value) =>
        value === forgotForm.newPassword ? Promise.resolve() : Promise.reject(new Error('两次输入的新密码不一致')),
      trigger: 'blur',
    },
  ],
}

function openForgot() {
  forgotForm.phone = form.phone || ''
  forgotForm.newPassword = ''
  forgotForm.confirmPassword = ''
  forgotError.value = ''
  forgotOpen.value = true
}

async function submitForgot() {
  forgotError.value = ''
  try {
    await forgotFormRef.value?.validate()
  } catch {
    return
  }
  forgotLoading.value = true
  try {
    await authApi.forgotPassword({
      phone: forgotForm.phone.trim(),
      newPassword: forgotForm.newPassword,
      confirmPassword: forgotForm.confirmPassword,
    })
    message.success('密码已重置，请使用新密码登录')
    forgotOpen.value = false
    form.phone = forgotForm.phone.trim()
    form.password = ''
    error.value = ''
    formRef.value?.clearValidate()
  } catch (e) {
    forgotError.value = e.message || '密码重置失败，请稍后重试'
  } finally {
    forgotLoading.value = false
  }
}

async function submit() {
  error.value = ''
  try {
    await formRef.value.validate()
  } catch {
    return
  }
  loading.value = true
  try {
    if (mode.value === 'register') {
      await auth.register({ phone: form.phone, password: form.password, name: form.name.trim() })
    } else {
      await auth.login(form.phone, form.password)
    }
    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : roleHome[auth.user.role]
    await router.replace(redirect || '/login')
  } catch (e) {
    if (mode.value === 'login' && e.status === 401) error.value = '手机号或密码错误；还没有账号可点击「患者注册」'
    else if (mode.value === 'register' && e.status === 409) error.value = '该手机号已经注册，请直接登录'
    else error.value = e.message
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="login">
    <section class="brand-hero">
      <div class="brand-row">
        <span class="brand-logo">医</span>
        <div>
          <b>云诊方</b>
          <small>MEDICINE PLATFORM</small>
        </div>
      </div>

      <div class="story">
        <a-typography-title :level="2" class="story-title">
          问诊、开方、审方<br />一条链路走完
        </a-typography-title>
        <a-typography-paragraph class="story-text">
          患者选医生发起问诊，医生在线开具处方，药师审核核销。每一步都有状态、有人、有时间，出了问题能追溯。
        </a-typography-paragraph>
        <a-space :size="12" wrap>
          <a-tag color="cyan">在线问诊</a-tag>
          <a-tag color="cyan">电子处方</a-tag>
          <a-tag color="cyan">药师审核</a-tag>
          <a-tag color="cyan">核销发药</a-tag>
        </a-space>
      </div>
    </section>

    <section class="form-side">
      <a-card class="card" :bordered="false">
        <a-tabs :active-key="mode" centered @change="switchMode">
          <a-tab-pane key="login" tab="账号登录">
            <a-typography-title :level="3" class="card-title">欢迎回来</a-typography-title>
            <a-typography-paragraph type="secondary" class="card-sub">
              使用系统手机号和密码登录
            </a-typography-paragraph>
          </a-tab-pane>
          <a-tab-pane key="register" tab="患者注册">
            <a-typography-title :level="3" class="card-title">创建患者账号</a-typography-title>
            <a-typography-paragraph type="secondary" class="card-sub">
              注册成功后自动登录；医生、药师账号由管理员创建
            </a-typography-paragraph>
          </a-tab-pane>
        </a-tabs>

        <a-alert v-if="error" :message="error" type="error" show-icon class="alert" />

        <a-form ref="formRef" :model="form" :rules="rules" layout="vertical" @finish="submit">
          <a-form-item v-if="mode === 'register'" label="姓名" name="name">
            <a-input v-model:value="form.name" size="large" placeholder="请输入真实姓名" allow-clear>
              <template #prefix><UserOutlined /></template>
            </a-input>
          </a-form-item>
          <a-form-item label="手机号" name="phone">
            <a-input v-model:value="form.phone" size="large" placeholder="11 位手机号" :maxlength="11" allow-clear>
              <template #prefix><MobileOutlined /></template>
            </a-input>
          </a-form-item>
          <a-form-item label="密码" name="password">
            <a-input-password v-model:value="form.password" size="large" placeholder="请输入密码">
              <template #prefix><LockOutlined /></template>
            </a-input-password>
          </a-form-item>
          <div v-if="mode === 'login'" class="forgot-row">
            <a-button type="link" size="small" class="forgot-link" @click="openForgot">
              忘记密码？
            </a-button>
          </div>
          <a-form-item v-if="mode === 'register'" label="确认密码" name="confirmPassword">
            <a-input-password v-model:value="form.confirmPassword" size="large" placeholder="请再次输入密码">
              <template #prefix><LockOutlined /></template>
            </a-input-password>
          </a-form-item>
          <a-button type="primary" html-type="submit" size="large" block :loading="loading">
            {{ mode === 'login' ? '登录' : '注册并登录' }}
          </a-button>
        </a-form>

        <div v-if="mode === 'login' && isDev" class="demo">
          <a-divider plain class="demo-divider">开发账号 · 密码均为 123456</a-divider>
          <a-space wrap>
            <a-button v-for="item in accounts" :key="item[1]" size="small" @click="fill(item[1])">
              {{ item[0] }} {{ item[1] }}
            </a-button>
          </a-space>
        </div>

        <a-typography-paragraph type="secondary" class="note">
          登录态仅保存在当前标签页，关闭页面即失效。
        </a-typography-paragraph>
      </a-card>
    </section>

    <a-modal
      v-model:open="forgotOpen"
      title="找回密码"
      :confirm-loading="forgotLoading"
      ok-text="重置密码"
      cancel-text="取消"
      :width="440"
      @ok="submitForgot"
      @cancel="forgotError = ''"
    >
      <a-alert v-if="forgotError" type="error" show-icon :message="forgotError" class="alert" />
      <a-typography-paragraph type="secondary" class="forgot-tip">
        输入注册手机号并设置新密码，重置后返回登录页使用新密码登录。
      </a-typography-paragraph>
      <a-form ref="forgotFormRef" :model="forgotForm" :rules="forgotRules" layout="vertical" @finish="submitForgot">
        <a-form-item label="手机号" name="phone">
          <a-input v-model:value="forgotForm.phone" size="large" placeholder="11 位手机号" :maxlength="11" allow-clear>
            <template #prefix><MobileOutlined /></template>
          </a-input>
        </a-form-item>
        <a-form-item label="新密码" name="newPassword">
          <a-input-password v-model:value="forgotForm.newPassword" size="large" placeholder="至少 6 位">
            <template #prefix><LockOutlined /></template>
          </a-input-password>
        </a-form-item>
        <a-form-item label="确认新密码" name="confirmPassword">
          <a-input-password v-model:value="forgotForm.confirmPassword" size="large" placeholder="请再次输入新密码">
            <template #prefix><LockOutlined /></template>
          </a-input-password>
        </a-form-item>
      </a-form>
    </a-modal>
  </div>
</template>

<style scoped>
.login {
  display: grid;
  min-height: 100vh;
  grid-template-columns: minmax(0, 1.05fr) minmax(0, 0.95fr);
}

.brand-hero {
  display: flex;
  flex-direction: column;
  gap: 48px;
  padding: 48px 6vw;
}

.brand-row {
  display: flex;
  align-items: center;
  gap: 12px;
  color: #fff;
}

.brand-logo {
  display: grid;
  place-items: center;
  width: 36px;
  height: 36px;
  border-radius: 10px;
  background: #fff;
  color: var(--brand);
  font-weight: 700;
}

.brand-row small {
  display: block;
  color: rgba(255, 255, 255, 0.65);
  font-size: 10px;
  letter-spacing: 0.08em;
}

.story {
  margin: auto 0;
  color: #fff;
}

.story-title {
  color: #fff !important;
}

.story-text {
  max-width: 520px;
  color: rgba(255, 255, 255, 0.85) !important;
  line-height: 1.9;
}

.form-side {
  display: grid;
  padding: 32px 6vw;
  place-items: center;
  background: var(--surface-muted);
}

.card {
  width: min(100%, 440px);
  box-shadow: 0 12px 40px rgba(20, 30, 80, 0.08);
}

.card-title {
  margin-bottom: 4px !important;
}

.card-sub {
  margin-bottom: 20px !important;
}

.alert {
  margin-bottom: 16px;
}

.forgot-row {
  display: flex;
  justify-content: flex-end;
  margin: -8px 0 8px;
}

.forgot-link {
  padding: 0;
  height: auto;
}

.forgot-tip {
  margin-bottom: 16px;
}

.demo {
  margin-top: 20px;
}

.demo-divider {
  margin: 12px 0;
  font-size: 12px;
}

.note {
  margin: 16px 0 0 !important;
  text-align: center;
  font-size: 12px;
}

@media (max-width: 900px) {
  .login {
    grid-template-columns: 1fr;
  }

  .brand-hero {
    display: none;
  }
}
</style>
