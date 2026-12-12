export function queryString(params) {
  const pairs = Object.entries(params)
    .filter(([, value]) => value != null && value !== '')
    .map(([key, value]) => encodeURIComponent(key) + '=' + encodeURIComponent(value))
  return pairs.length ? '?' + pairs.join('&') : ''
}

// 上传返回 JSON 字符串，普通请求返回对象，下载成功只返回临时路径。
export function unwrap(response) {
  const { statusCode, tempFilePath } = response
  if (statusCode === 204) return null
  if (statusCode === 200 && tempFilePath) return tempFilePath
  let body = response.data
  if (typeof body === 'string') {
    try {
      body = JSON.parse(body)
    } catch {
      body = null
    }
  }
  if (statusCode >= 200 && statusCode < 300 && body?.code === 0) return body.data
  const fallback = statusCode === 401 ? '登录已过期，请重新登录' : '请求失败，请稍后重试'
  throw Object.assign(new Error(body?.message || fallback), { status: statusCode, code: body?.code })
}

export function createClient(base, transport, session) {
  return async function request(path, { method = 'GET', data, filePath, download, anonymous } = {}) {
    const token = anonymous ? '' : session.token
    if (!anonymous && !token) throw new Error('请先登录')
    const options = {
      url: base + path,
      header: token ? { Authorization: 'Bearer ' + token } : {},
      timeout: 20000,
    }
    let result
    try {
      if (filePath) {
        result = await transport.uploadFile({ ...options, filePath, name: 'file' })
      } else if (download) {
        result = await transport.downloadFile(options)
      } else {
        result = await transport.request({ ...options, method, data })
      }
    } catch {
      throw new Error('网络连接失败，请检查网络后重试')
    }
    if (token && session.token !== token) throw new Error('登录状态已变更')
    if (token && result.statusCode === 401) session.toLogin()
    return unwrap(result)
  }
}
