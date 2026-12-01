export type Role = 'USER' | 'ADMIN'

export interface TokenResponse {
  accessToken: string
  tokenType: 'Bearer'
  expiresAt: string
  username: string
  roles: Role[]
}

export interface Session {
  username: string
  roles: Role[]
  expiresAt: string
}

export interface Book {
  id: number
  title: string
  author: string
  price: number
}

export interface Order {
  id: number
  username: string
  bookId: number
  bookTitle: string
  quantity: number
  total: number
  createdAt: string
}
