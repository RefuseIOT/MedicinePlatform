import { useAuthStore } from '@/stores/auth'

const API_BASE = import.meta.env.VITE_API_BASE_URL || '/api/v1'

export class ApiError extends Error {
  constructor(message, { status = 0, code = 0, traceId = '', details = null } = {}) {
    super(message)
    this.name = 'ApiError'
    Object.assign(this, { status, code, traceId, details })
  }
}

function createUrl(path, query) {
  const url = new URL(`${API_BASE}${path}`, window.location.origin)
  Object.entries(query || {}).forEach(([key, value]) => {
    if (value !== '' && value !== undefined && value !== null) url.searchParams.set(key, value)
  })
  return `${url.pathname}${url.search}`
}

export async function request(path, options = {}) {  const auth = useAuthStore()
  const headers = new Headers(options.headers)
  if (auth.token) headers.set('Authorization', `Bearer ${auth.token}`)
  if (options.body && !(options.body instanceof FormData)) headers.set('Content-Type', 'application/json')
  let response
  try {
    response = await fetch(createUrl(path, options.query), {
      ...options,
      headers,
      body: options.body instanceof FormData ? options.body : options.body ? JSON.stringify(options.body) : undefined,
    })
  } catch {
    throw new ApiError('无法连接后端服务，请确认后端已启动')
  }
  const payload = response.status === 204 ? null : await response.json().catch(() => null)
  if (!response.ok || (payload && payload.code !== 0)) {
    if (response.status === 401) auth.clear()
    const fallbackMessage = response.status >= 500
      ? '后端服务暂不可用，请确认后端已启动'
      : response.status === 404
        ? '请求的接口不存在，请确认后端版本已更新'
        : '请求失败，请稍后重试'
    throw new ApiError(payload?.message || fallbackMessage, {
      status: response.status, code: payload?.code, traceId: payload?.traceId, details: payload?.data,
    })
  }
  return payload?.data ?? null
}

/**
 * 取二进制资源（问诊图片）：<img src> 带不了 Authorization，所以先按原样 fetch 再转 Blob，
 * 由调用方创建 objectURL 显示，组件卸载时负责 revoke。
 */
export async function requestBlob(path) {
  const auth = useAuthStore()
  const headers = new Headers()
  if (auth.token) headers.set('Authorization', `Bearer ${auth.token}`)
  let response
  try {
    response = await fetch(`${API_BASE}${path}`, { headers })
  } catch {
    throw new ApiError('图片加载失败，请检查网络')
  }
  if (!response.ok) {
    if (response.status === 401) auth.clear()
    throw new ApiError('图片加载失败', { status: response.status })
  }
  return response.blob()
}
