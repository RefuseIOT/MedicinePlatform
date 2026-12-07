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

export async function request(path, options = {}) {
  const auth = useAuthStore()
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
    throw new ApiError('无法连接后端服务，请确认 Spring Boot 已在 8082 端口启动')
  }
  const payload = response.status === 204 ? null : await response.json().catch(() => null)
  if (!response.ok || (payload && payload.code !== 0)) {
    if (response.status === 401) auth.clear()
    const fallbackMessage = response.status >= 500
      ? '后端服务暂不可用，请确认 Spring Boot 已在 8082 端口启动'
      : response.status === 404
        ? '请求的接口不存在，请确认后端版本已更新'
        : '请求失败，请稍后重试'
    throw new ApiError(payload?.message || fallbackMessage, {
      status: response.status, code: payload?.code, traceId: payload?.traceId, details: payload?.data,
    })
  }
  return payload?.data ?? null
}
