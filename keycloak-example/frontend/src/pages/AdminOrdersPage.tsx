import { useEffect, useState } from 'react'
import { api, errorMessage } from '../api/client'
import type { Order } from '../api/types'
import { OrdersTable } from './OrdersTable'

export function AdminOrdersPage() {
  const [orders, setOrders] = useState<Order[]>([])
  const [error, setError] = useState('')

  useEffect(() => {
    api.get<Order[]>('/orders').then((r) => setOrders(r.data)).catch((e) => setError(errorMessage(e)))
  }, [])

  return (
    <>
      <h1>All Orders <span className="badge badge-admin">ADMIN</span></h1>
      {error && <p className="error">{error}</p>}
      <OrdersTable orders={orders} showUser />
    </>
  )
}
