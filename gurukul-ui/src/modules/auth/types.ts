export type AccessRole = 'ADMIN' | 'ASSOCIATE' | 'TEACHER' | 'STUDENT' | 'TEMP'

export const ACCESS_LEVEL_MAP: Record<AccessRole, number> = {
  ADMIN: 1,
  ASSOCIATE: 2,
  TEACHER: 3,
  STUDENT: 4,
  TEMP: 5,
}

export interface AuthUser {
  userId?: number
  sub: string
  username: string
  email: string
  companyId: number | null
  roles: string[]
  access: AccessRole
  accessLevel: number
  isGurukulAdmin: boolean
  isCompanyAdmin: boolean
}

export interface CompanyDto {
  companyId: number
  name: string
  code: string
  createdAt?: string
  updatedAt?: string
}

export interface UserDto {
  userId: number
  username: string
  email: string
  companyId: number
  access: AccessRole
  enabled: boolean
  createdAt?: string
}

export interface CreateCompanyRequest {
  name: string
  code: string
}

export interface CreateUserRequest {
  username: string
  email: string
  password: string
  companyId: number
  access: AccessRole
}

export interface UpdateUserRequest {
  username: string
  email: string
  password?: string
  companyId: number
  access: AccessRole
}
