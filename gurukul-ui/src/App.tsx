import { BrowserRouter, Navigate, Route, Routes } from 'react-router'
import { RootLayout } from './layouts/RootLayout'
import { CoursesPage } from './pages/CoursesPage'
import { HomePage } from './pages/HomePage'
import { SubscriptionsPage } from './pages/SubscriptionsPage'

export function App() {
  return (
    <BrowserRouter>
      <Routes>
        <Route element={<RootLayout />}>
          <Route index element={<HomePage />} />
          <Route path="courses" element={<CoursesPage />} />
          <Route path="subscriptions" element={<SubscriptionsPage />} />
          <Route path="*" element={<Navigate to="/" replace />} />
        </Route>
      </Routes>
    </BrowserRouter>
  )
}

export default App
