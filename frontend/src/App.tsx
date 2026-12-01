import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom'
import { AuthProvider } from './auth/AuthContext'
import { ProtectedRoute } from './auth/ProtectedRoute'
import { Navbar } from './components/Navbar'
import { AdminBooksPage } from './pages/AdminBooksPage'
import { AdminOrdersPage } from './pages/AdminOrdersPage'
import { BooksPage } from './pages/BooksPage'
import { ForbiddenPage } from './pages/ForbiddenPage'
import { LoginPage } from './pages/LoginPage'
import { MyOrdersPage } from './pages/MyOrdersPage'
import { RegisterPage } from './pages/RegisterPage'
import { SecurityLabPage } from './pages/SecurityLabPage'

export default function App() {
  return (
    <BrowserRouter>
      <AuthProvider>
        <Navbar />
        <main>
          <Routes>
            {/* public */}
            <Route path="/" element={<BooksPage />} />
            <Route path="/login" element={<LoginPage />} />
            <Route path="/register" element={<RegisterPage />} />
            <Route path="/lab" element={<SecurityLabPage />} />
            <Route path="/forbidden" element={<ForbiddenPage />} />

            {/* USER */}
            <Route path="/orders" element={<ProtectedRoute role="USER"><MyOrdersPage /></ProtectedRoute>} />

            {/* ADMIN */}
            <Route path="/admin/books" element={<ProtectedRoute role="ADMIN"><AdminBooksPage /></ProtectedRoute>} />
            <Route path="/admin/orders" element={<ProtectedRoute role="ADMIN"><AdminOrdersPage /></ProtectedRoute>} />

            <Route path="*" element={<Navigate to="/" replace />} />
          </Routes>
        </main>
      </AuthProvider>
    </BrowserRouter>
  )
}
