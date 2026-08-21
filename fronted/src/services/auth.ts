import type { LoginPayload, UserRole, UserSession } from '@/types/auth'

const SESSION_KEY = 'daily-report-session'

export async function login(payload: LoginPayload): Promise<UserSession> {
  const response = await fetch('/api/auth/login', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload),
  })

  if (!response.ok) {
    const result = await response.json().catch(() => ({ message: '登录失败，请稍后重试' }))
    throw new Error(result.message || '账号或密码错误')
  }

  const session = (await response.json()) as UserSession
  sessionStorage.setItem(SESSION_KEY, JSON.stringify(session))
  return session
}

export function getSession(): UserSession | null {
  const raw = sessionStorage.getItem(SESSION_KEY)
  if (!raw) return null

  try {
    return JSON.parse(raw) as UserSession
  } catch {
    sessionStorage.removeItem(SESSION_KEY)
    return null
  }
}

export function logout() {
  sessionStorage.removeItem(SESSION_KEY)
}

export async function apiFetch<T>(path: string, init: RequestInit = {}): Promise<T> {
  const session = getSession()
  const headers = new Headers(init.headers)
  if (init.body && !headers.has('Content-Type')) headers.set('Content-Type', 'application/json')
  if (session?.token) headers.set('Authorization', `Bearer ${session.token}`)

  const response = await fetch(path, { ...init, headers })
  if (!response.ok) {
    const result = await response.json().catch(() => ({}))
    throw new Error(result.message || result.detail || result.error || result.title || '请求失败，请稍后重试')
  }
  // 删除、状态切换等接口可能返回 204，或返回 200 但没有响应正文。
  // 先读取文本再解析，避免对空正文调用 response.json() 导致
  // “Unexpected end of JSON input”。
  if (response.status === 204) return undefined as T
  const text = await response.text()
  if (!text.trim()) return undefined as T
  return JSON.parse(text) as T
}

export function homePathForRole(role: UserRole) {
  const paths: Record<UserRole, string> = {
    SALESPERSON: '/sales/home',
    MANAGER: '/manager/home',
    GENERAL_MANAGER: '/general-manager/home',
  }
  return paths[role]
}
