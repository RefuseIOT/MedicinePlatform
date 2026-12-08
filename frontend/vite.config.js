import { readFileSync } from 'node:fs'
import { fileURLToPath, URL } from 'node:url'

import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import vueDevTools from 'vite-plugin-vue-devtools'

/**
 * 后端端口只认仓库根目录的 application-local.ymlapplication-local.yml
 * 回退与后端保持一致，Spring Boot 默认 8080
 */
function resolveBackendPort() {
  const file = fileURLToPath(new URL('../application-local.yml', import.meta.url))
  try {
    const text = readFileSync(file, 'utf8')
    const matched = text.match(/^server:[ \t]*\r?\n(?:[ \t]+#.*\r?\n)*[ \t]+port:[ \t]*(\d+)/m)
    if (matched) return Number(matched[1])
    console.warn('[vite] ' + file + ' 中没有 server.port，后端端口回退为 8080')
  } catch {
    console.warn('[vite] 未找到 ' + file + '，后端端口回退为 8080')
  }
  return 8080
}

const backendPort = resolveBackendPort()

// https://vite.dev/config/
export default defineConfig({
  plugins: [
    vue(),
    vueDevTools(),
  ],
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url)),
    },
  },
  server: {
    proxy: {
      '/api': {
        target: 'http://localhost:' + backendPort,
        changeOrigin: true,
      },
    },
  },
})
