import { defineConfig, loadEnv } from 'vite'
import uni from '@dcloudio/vite-plugin-uni'

export default defineConfig(({ mode }) => {
  const { VITE_WEIXIN_APPID } = loadEnv(mode, process.cwd())
  return {
    plugins: [
      uni.default(),
      {
        name: 'patient-weixin-appid',
        enforce: 'post',
        generateBundle(_, bundle) {
          const project = bundle['project.config.json']
          if (!project || !VITE_WEIXIN_APPID) return
          const config = JSON.parse(project.source)
          config.appid = VITE_WEIXIN_APPID
          project.source = JSON.stringify(config, null, 2)
        },
      },
    ],
  }
})
