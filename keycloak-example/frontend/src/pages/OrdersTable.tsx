import type { Order } from '../api/types'

export function OrdersTable({ orders, showUser }: { orders: Order[]; showUser?: boolean }) {
  if (orders.length === 0) return <p className="muted">No orders yet.</p>
  return (
    <table>
      <thead>
        <tr>
          <th>#</th>
          {showUser && <th>User</th>}
          <th>Book</th>
          <th>Qty</th>
          <th>Total</th>
          <th>Date</th>
        </tr>
      </thead>
      <tbody>
        {orders.map((o) => (
          <tr key={o.id}>
            <td>{o.id}</td>
            {showUser && <td>{o.username}</td>}
            <td>{o.bookTitle}</td>
            <td>{o.quantity}</td>
            <td>${Number(o.total).toFixed(2)}</td>
            <td>{new Date(o.createdAt).toLocaleString()}</td>
          </tr>
        ))}
      </tbody>
    </table>
  )
}
