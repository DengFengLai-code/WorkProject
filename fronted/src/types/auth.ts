export type UserRole = 'SALESPERSON' | 'MANAGER' | 'GENERAL_MANAGER'

export interface UserSession {
  token: string
  userId: number
  username: string
  displayName: string
  role: UserRole
  roleName: string
}

export interface LoginPayload {
  username: string
  password: string
}
