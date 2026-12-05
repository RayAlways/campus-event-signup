export class ApiError extends Error {
  constructor(error, requestId) {
    super(error.message)
    this.code = error.code
    this.fields = error.details?.fields ?? {}
    this.requestId = requestId
  }
}

export class SubmissionError extends Error {
  constructor(stage, cause) {
    super(stage === 'csrf'
      ? '安全令牌获取失败，尚未提交注册，请重试。'
      : '无法确认注册结果，请检查网络后重试；若提示用户名已使用，请保留原账号信息。', { cause })
    this.stage = stage
    this.requestId = cause?.requestId
  }
}

export const REQUEST_TIMEOUT_MS = 10000

async function read(response) {
  const body = await response.json()
  if (!response.ok) throw new ApiError(body.error, body.requestId)
  return body.data
}

async function request(url, options) {
  const controller = new AbortController()
  let timer
  try {
    // Bound both the fetch and response-body read, even if a transport ignores abort.
    return await Promise.race([
      fetch(url, { ...options, signal: controller.signal }).then(read),
      new Promise((_, reject) => {
        timer = setTimeout(() => {
          controller.abort()
          reject(new Error('Request timed out'))
        }, REQUEST_TIMEOUT_MS)
      }),
    ])
  } finally {
    clearTimeout(timer)
  }
}

// Fetch a current token for each deliberate submission; never persist credentials.
export async function registerAccount(fields) {
  let csrf
  try {
    csrf = await request('/api/auth/csrf', { credentials: 'same-origin', cache: 'no-store' })
  } catch (error) {
    throw new SubmissionError('csrf', error)
  }
  try {
    return await request('/api/auth/register', {
      method: 'POST', credentials: 'same-origin',
      headers: { 'Content-Type': 'application/json', [csrf.headerName]: csrf.token },
      body: JSON.stringify(fields),
    })
  } catch (error) {
    if (error instanceof ApiError) throw error
    throw new SubmissionError('register', error)
  }
}