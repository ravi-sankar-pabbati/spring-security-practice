import { useEffect, useState } from 'react'
import { api, errorMessage } from '../api/client'
import type { Order } from '../api/types'
import { OrdersTable } from './OrdersTable'

export function MyOrdersPage() {
  const [orders, setOrders] = useState<Order[]>([])
  const [error, setError] = useState('')

  useEffect(() => {
    // The server decides whose orders these are from the JWT - we never send a username.
    api.get<Order[]>('/orders/me').then((r) => setOrders(r.data)).catch((e) => setError(errorMessage(e)))
  }, [])

  return (
    <>
      <h1>My Orders</h1>
      {error && <p className="error">{error}</p>}
      <OrdersTable orders={orders} />
    </>
  )
}
