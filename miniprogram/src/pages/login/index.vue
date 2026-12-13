<script setup>
import { ref } from 'vue'
import { onReady } from '@dcloudio/uni-app'
import { useApi } from '../../services/api.js'
import { useSession } from '../../stores/session.js'

const api = useApi()
const session = useSession()
const phone = ref('')
const password = ref('')
const repeat = ref('')
const name = ref('')
const register = ref(false)
const busy = ref(false)
const error = ref('')

function enter() {
  uni.reLaunch({ url: '/pages/doctors/index' })
}

onReady(async () => {
  if (!session.token) return
  busy.value = true
  try {
    const user = await api.me()
    session.accept({ user, token: session.token })
    enter()
  } catch (e) {
    error.value = e.message
  } finally {
    busy.value = false
  }
})

function changeMode() {
  register.value = !register.value
  error.value = ''
  repeat.value = ''
  password.value = ''
}

async function submit() {
  if (busy.value) return
  if (!/^1[3-9]\d{9}$/.test(phone.value)) return (error.value = '请输入正确的手机号')
  if (register.value && !name.value.trim()) return (error.value = '请输入姓名')
  if (password.value.length < 6) return (error.value = '请输入至少 6 位密码')
  if (register.value && password.value !== repeat.value) return (error.value = '两次密码不一致')
  busy.value = true
  error.value = ''
  try {
    if (register.value) {
      await api.register({ phone: phone.value, password: password.value, name: name.value.trim() })
      register.value = false
      repeat.value = ''
    }
    session.accept(await api.login(phone.value, password.value))
    password.value = ''
    enter()
  } catch (e) {
    error.value = e.status === 401 ? '手机号或密码错误' : e.message
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <view class="page login">
    <view class="row brand"><view class="mark">医</view>云诊方</view>
    <view class="card">
      <view class="title">{{ register ? '患者注册' : '患者登录' }}</view>
      <view v-if="register" class="field">姓名
        <input v-model="name" maxlength="50" placeholder="请输入真实姓名" :disabled="busy" />
      </view>
      <view class="field">手机号
        <input v-model="phone" type="number" maxlength="11" placeholder="11 位手机号" :disabled="busy" />
      </view>
      <view class="field">密码
        <input v-model="password" password maxlength="64" placeholder="至少 6 位" :disabled="busy" @confirm="!register && submit()" />
      </view>
      <view v-if="register" class="field">确认密码
        <input v-model="repeat" password maxlength="64" placeholder="请再次输入密码" :disabled="busy" @confirm="submit" />
      </view>
      <view v-if="error" class="error">{{ error }}</view>
      <button class="primary" :loading="busy" :disabled="busy" @tap="submit">{{ register ? '注册并登录' : '登录' }}</button>
      <button class="link space" :disabled="busy" @tap="changeMode">{{ register ? '已有账号，去登录' : '注册患者账号' }}</button>
    </view>
  </view>
</template>

<style scoped>
.login { min-height: 100vh; padding: 92rpx 40rpx; background: linear-gradient(160deg, #e2e9ff, #f4f6fb 65%); }
.brand { margin: 0 0 64rpx 12rpx; color: var(--brand); font-size: 48rpx; font-weight: 700; }
.mark { background: var(--brand); color: white; width: 84rpx; line-height: 84rpx; text-align: center; border-radius: 24rpx; }
.card { padding: 44rpx 36rpx; }
</style>
