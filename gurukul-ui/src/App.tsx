import { lazy, Suspense } from 'react'
import { BrowserRouter, Navigate, Route, Routes } from 'react-router'
import { AuthProvider } from './modules/auth/AuthContext'
import { DashboardRedirect } from './modules/auth/DashboardRedirect'
import { LoginPage } from './modules/auth/LoginPage'
import { ProtectedRoute } from './modules/auth/ProtectedRoute'
import { ResetPasswordPage } from './modules/auth/ResetPasswordPage'
import { SignUpPage } from './modules/auth/SignUpPage'
import { DashboardLayout } from './shared/layout/DashboardLayout'
import { ThemeProvider } from './shared/theme/ThemeProvider'

// Route-level code splitting so each module loads on demand without bloating initial bundle
const GurukulAdminDashboardPage = lazy(() =>
  import('./modules/auth/GurukulAdminDashboardPage').then((m) => ({
    default: m.GurukulAdminDashboardPage,
  })),
)
const CompanyAdminDashboardPage = lazy(() =>
  import('./modules/auth/CompanyAdminDashboardPage').then((m) => ({
    default: m.CompanyAdminDashboardPage,
  })),
)
const CoursesPage = lazy(() =>
  import('./modules/course/CoursesPage').then((m) => ({ default: m.CoursesPage })),
)
const QuizzesPage = lazy(() =>
  import('./modules/quiz/QuizzesPage').then((m) => ({ default: m.QuizzesPage })),
)
const NotesPage = lazy(() =>
  import('./modules/resource/NotesPage').then((m) => ({ default: m.NotesPage })),
)
const AttendancePage = lazy(() =>
  import('./modules/attendance/AttendancePage').then((m) => ({ default: m.AttendancePage })),
)
const ChatPage = lazy(() =>
  import('./modules/chat/ChatPage').then((m) => ({ default: m.ChatPage })),
)
const ClassroomStudioPage = lazy(() =>
  import('./modules/studio/ClassroomStudioPage').then((m) => ({ default: m.ClassroomStudioPage })),
)
const SubscriptionsPage = lazy(() =>
  import('./modules/subscription/SubscriptionsPage').then((m) => ({
    default: m.SubscriptionsPage,
  })),
)

function PageLoader() {
  return (
    <div className="flex min-h-[40vh] items-center justify-center animate-fade-in">
      <div className="flex items-center gap-3 rounded-xl border border-outline-variant/60 bg-surface-lowest px-4 py-2.5 shadow-sm">
        <span className="h-4 w-4 animate-spin rounded-full border-2 border-brand border-t-transparent" />
        <span className="text-xs font-medium text-ink-muted">Loading workspace...</span>
      </div>
    </div>
  )
}

export function App() {
  return (
    <ThemeProvider>
      <AuthProvider>
        <BrowserRouter>
          <Suspense fallback={<PageLoader />}>
            <Routes>
              <Route path="/login" element={<LoginPage />} />
              <Route path="/signup" element={<SignUpPage />} />
              <Route path="/reset-password" element={<ResetPasswordPage />} />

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
          </Suspense>
        </BrowserRouter>
      </AuthProvider>
    </ThemeProvider>
  )
}

export default App
