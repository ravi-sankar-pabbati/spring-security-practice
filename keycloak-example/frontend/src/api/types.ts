export type Role = 'USER' | 'ADMIN'

export interface Session {
  /** Keycloak's user id: stable, never reused */
  sub: string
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
  ownerSub: string
  username: string
  bookId: number
  bookTitle: string
  quantity: number
  total: number
  createdAt: string
}
