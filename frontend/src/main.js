import 'ant-design-vue/dist/reset.css'
import './assets/antd.css'
import { createApp } from 'vue'
import Antd from 'ant-design-vue'
import { createPinia } from 'pinia'
import App from './App.vue'
import router from './router'
import { useAuthStore } from './stores/auth'

const app = createApp(App)
const pinia = createPinia()
app.use(pinia)
app.use(Antd)
app.use(router)
useAuthStore(pinia).restore().finally(() => app.mount('#app'))
