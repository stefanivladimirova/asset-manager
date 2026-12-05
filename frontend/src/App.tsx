import { BrowserRouter, Routes, Route, Navigate } from 'react-router-dom'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { AuthProvider } from '@/context/AuthContext'
import { AppLayout } from '@/components/layout/AppLayout'
import LoginPage       from '@/pages/LoginPage'
import DashboardPage   from '@/pages/DashboardPage'
import ServersPage     from '@/pages/ServersPage'
import ServerDetailPage from '@/pages/ServerDetailPage'
import VmsPage         from '@/pages/VmsPage'
import MonitoringPage  from '@/pages/MonitoringPage'
import DepreciationPage from '@/pages/DepreciationPage'
import MaintenancePage from '@/pages/MaintenancePage'
import UsersPage       from '@/pages/UsersPage'
import RequestsPage    from '@/pages/RequestsPage'
import ProcurementPage from '@/pages/ProcurementPage'
import ProfilePage     from '@/pages/ProfilePage'
import SecurityPage    from '@/pages/SecurityPage'

const qc = new QueryClient({
  defaultOptions: { queries: { retry: 1, staleTime: 30_000, throwOnError: false } },
})

export default function App() {
  return (
    <QueryClientProvider client={qc}>
      <AuthProvider queryClient={qc}>
        <BrowserRouter>
          <Routes>
            <Route path="/login" element={<LoginPage />} />
            <Route element={<AppLayout />}>
              <Route index element={<Navigate to="/dashboard" replace />} />
              <Route path="/dashboard"   element={<DashboardPage />} />
              <Route path="/servers"     element={<ServersPage />} />
              <Route path="/servers/:id" element={<ServerDetailPage />} />
              <Route path="/vms"         element={<VmsPage />} />
              <Route path="/monitoring"  element={<MonitoringPage />} />
              <Route path="/depreciation" element={<DepreciationPage />} />
              <Route path="/maintenance" element={<MaintenancePage />} />
              <Route path="/users"       element={<UsersPage />} />
              <Route path="/requests"    element={<RequestsPage />} />
              <Route path="/procurement" element={<ProcurementPage />} />
              <Route path="/profile"     element={<ProfilePage />} />
              <Route path="/security"    element={<SecurityPage />} />
            </Route>
            <Route path="*" element={<Navigate to="/dashboard" replace />} />
          </Routes>
        </BrowserRouter>
      </AuthProvider>
    </QueryClientProvider>
  )
}

