import { BrowserRouter, Navigate, Route, Routes } from 'react-router'
import { AuthProvider } from './modules/auth/AuthContext'
import { CompanyAdminDashboardPage } from './modules/auth/CompanyAdminDashboardPage'
import { DashboardRedirect } from './modules/auth/DashboardRedirect'
import { GurukulAdminDashboardPage } from './modules/auth/GurukulAdminDashboardPage'
import { LoginPage } from './modules/auth/LoginPage'
import { ProtectedRoute } from './modules/auth/ProtectedRoute'
import { SignUpPage } from './modules/auth/SignUpPage'
import { AttendancePage } from './modules/attendance/AttendancePage'
import { ChatPage } from './modules/chat/ChatPage'
import { CoursesPage } from './modules/course/CoursesPage'
import { QuizzesPage } from './modules/quiz/QuizzesPage'
import { NotesPage } from './modules/resource/NotesPage'
import { ClassroomStudioPage } from './modules/studio/ClassroomStudioPage'
import { SubscriptionsPage } from './modules/subscription/SubscriptionsPage'
import { DashboardLayout } from './shared/layout/DashboardLayout'
import { ThemeProvider } from './shared/theme/ThemeProvider'

export function App() {
  return (
    <ThemeProvider>
      <AuthProvider>
        <BrowserRouter>
          <Routes>
            <Route path="/login" element={<LoginPage />} />
            <Route path="/signup" element={<SignUpPage />} />

            <Route
              element={
                <ProtectedRoute>
                  <DashboardLayout />
                </ProtectedRoute>
              }
            >
              <Route index element={<DashboardRedirect />} />
              <Route
                path="/admin/dashboard"
                element={
                  <ProtectedRoute requireGurukulAdmin>
                    <GurukulAdminDashboardPage />
                  </ProtectedRoute>
                }
              />
              <Route
                path="/company/dashboard"
                element={
                  <ProtectedRoute requireCompanyAdmin>
                    <CompanyAdminDashboardPage />
                  </ProtectedRoute>
                }
              />
              <Route path="/courses" element={<CoursesPage />} />
              <Route path="/quizzes" element={<QuizzesPage />} />
              <Route path="/notes" element={<NotesPage />} />
              <Route path="/attendance" element={<AttendancePage />} />
              <Route path="/chat" element={<ChatPage />} />
              <Route path="/studio" element={<ClassroomStudioPage />} />
              <Route path="/subscriptions" element={<SubscriptionsPage />} />
            </Route>

            <Route path="*" element={<Navigate to="/" replace />} />
          </Routes>
        </BrowserRouter>
      </AuthProvider>
    </ThemeProvider>
  )
}

export default App
