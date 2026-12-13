import { defineStore } from 'pinia'

const key = 'medicine.patient.token'

export const useSession = defineStore('patient', {
  state: () => ({
    token: uni.getStorageSync(key) || '',
    user: null,
    drafts: {},
  }),
  actions: {
    accept({ user, token }) {
      if (user?.role !== 'PATIENT') {
        this.clear()
        throw new Error('请使用患者账号登录')
      }
      uni.setStorageSync(key, token)
      this.token = token
      this.user = user
    },
    clear() {
      this.token = ''
      this.user = null
      this.drafts = {}
      uni.removeStorageSync(key)
    },
    toLogin() {
      this.clear()
      uni.reLaunch({ url: '/pages/login/index' })
    },
  },
})
