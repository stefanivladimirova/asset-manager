import api from './api'
import type {
  LoginRequest, LoginResponse, ServerSummary, PhysicalServer,
  StatusTransition, FleetMonitor, ServerMonitor, DepreciationDetail,
  MaintenanceWindow, Page, UserSummaryDto, ResourceRequest,
  Supplier, Offer, PurchaseOrder, VmDto, VmAccessGrant, VmMetric, VmLifecycleEvent,
  ContainerConfig, ServerDocument,
  DeliveryDocument, HardwareHistory, DecommissionRecord, WarrantyAlert,
  FleetDepreciationSummary, SecurityAuditReport, AuditEvent, NotificationDto, RepairCostDto,
} from '@/types'

// Auth
export const login = (data: LoginRequest) =>
  api.post<LoginResponse>('/auth/login', data).then(r => r.data)

export const loginMfa = (userId: string, totpCode: string) =>
  api.post<LoginResponse>('/auth/login/mfa', { userId, totpCode }).then(r => r.data)

export const logout = () =>
  api.post('/auth/logout', { refreshToken: localStorage.getItem('refresh_token') })

// Profile / MFA
export const getMe = () =>
  api.get<{ id: string; username: string; email: string; fullName: string | null; department: string | null; mfaEnabled: boolean }>('/auth/me').then(r => r.data)

export const getMfaSetup = () =>
  api.get<{ secret: string; qrCodeUri: string }>('/auth/mfa/setup').then(r => r.data)

export const confirmEnableMfa = (totpCode: string) =>
  api.post('/auth/mfa/enable', { totpCode })

export const confirmDisableMfa = (totpCode: string) =>
  api.post('/auth/mfa/disable', { totpCode })

// Servers
export const getServers = (params?: { status?: string; page?: number; size?: number }) =>
  api.get<Page<ServerSummary>>('/servers', { params }).then(r => r.data)

export const getServer = (id: string) =>
  api.get<PhysicalServer>(`/servers/${id}`).then(r => r.data)

export const getServerTransitions = (id: string) =>
  api.get<StatusTransition[]>(`/servers/${id}/transitions`).then(r => r.data)

export const postServerTransition = (id: string, event: string, notes?: string) =>
  api.post<PhysicalServer>(`/servers/${id}/transitions`, { event, notes }).then(r => r.data)

export const createServer = (data: Record<string, unknown>) =>
  api.post<PhysicalServer>('/servers', data).then(r => r.data)

export const updateServer = (id: string, data: Record<string, unknown>) =>
  api.patch<PhysicalServer>(`/servers/${id}`, data).then(r => r.data)

// Delivery documents (uploaded during DELIVER transition)
export const getDeliveryDocuments = (id: string) =>
  api.get<DeliveryDocument[]>(`/servers/${id}/documents`).then(r => r.data)

// Hardware history
export const getHardwareHistory = (id: string) =>
  api.get<HardwareHistory[]>(`/servers/${id}/hardware-history`).then(r => r.data)

export const recordHardwareUpgrade = (id: string, data: {
  changeType: string; component: string; newValue: string
  oldValue?: string; cost?: number; notes?: string
}) => api.post<HardwareHistory>(`/servers/${id}/hardware-upgrades`, data).then(r => r.data)

// Decommission
export const decommissionServer = (id: string, data: {
  reason: string; vmDisposition: string; totpCode: string
  targetServerId?: string; notes?: string
}) => api.post<DecommissionRecord>(`/servers/${id}/decommission`, data).then(r => r.data)

export const getDecommissionHistory = (id: string) =>
  api.get<DecommissionRecord[]>(`/servers/${id}/decommission/history`).then(r => r.data)

// Warranty alerts
export const getWarrantyAlerts = () =>
  api.get<WarrantyAlert[]>('/servers/warranty-alerts').then(r => r.data)

// Upcoming maintenance
export const getUpcomingMaintenance = (days = 14) =>
  api.get<MaintenanceWindow[]>('/maintenance/upcoming', { params: { days } }).then(r => r.data)

// Server attachments (uploaded files)
export const getServerDocuments = (id: string) =>
  api.get<ServerDocument[]>(`/servers/${id}/attachments`).then(r => r.data)

export const uploadServerDocument = (id: string, file: File) => {
  const form = new FormData()
  form.append('file', file)
  return api.post<ServerDocument>(`/servers/${id}/attachments`, form, {
    headers: { 'Content-Type': 'multipart/form-data' },
  }).then(r => r.data)
}

export const downloadServerDocument = async (serverId: string, docId: number, filename: string) => {
  const response = await api.get(`/servers/${serverId}/attachments/${docId}/download`, {
    responseType: 'blob',
  })
  const url = URL.createObjectURL(response.data)
  const a = document.createElement('a')
  a.href = url
  a.download = filename
  a.click()
  URL.revokeObjectURL(url)
}

export const deleteServerDocument = (serverId: string, docId: number) =>
  api.delete(`/servers/${serverId}/attachments/${docId}`)

export const getServerDocumentDownloadUrl = (serverId: string, docId: number) =>
  `/api/servers/${serverId}/attachments/${docId}/download`

export const recordDelivery = (id: string, data: Record<string, unknown>) =>
  api.post(`/servers/${id}/delivery`, data).then(r => r.data)

export const recordInstallation = (id: string, data: Record<string, unknown>) =>
  api.post(`/servers/${id}/installation`, data).then(r => r.data)

export const recordActivation = (id: string, notes?: string) =>
  api.post(`/servers/${id}/activation`, { notes }).then(r => r.data)

// Monitoring
export const getFleetMonitor = () =>
  api.get<FleetMonitor>('/monitoring/fleet').then(r => r.data)

export const getServerMonitor = (id: string) =>
  api.get<ServerMonitor>(`/monitoring/servers/${id}`).then(r => r.data)

export const refreshMetrics = () =>
  api.post<{ snapshotsGenerated: number }>('/monitoring/fleet/refresh').then(r => r.data)

// Depreciation
export const getDepreciationReport = (id: string) =>
  api.get<DepreciationDetail>(`/servers/${id}/depreciation`).then(r => r.data)

export const getFleetDepreciationSummary = () =>
  api.get<FleetDepreciationSummary>('/servers/depreciation/summary').then(r => r.data)

// Maintenance
export const getMaintenanceHistory = (serverId: string) =>
  api.get<MaintenanceWindow[]>(`/servers/${serverId}/maintenance`).then(r => r.data)

export const scheduleMaintenance = (serverId: string, data: {
  maintenanceType: string; description?: string
  scheduledStart: string; scheduledEnd?: string
  technicianId?: string; externalTicketRef?: string
}) => api.post<MaintenanceWindow>(`/servers/${serverId}/maintenance`, data).then(r => r.data)

export const startMaintenance = (serverId: string, windowId: number, notes?: string) =>
  api.post<MaintenanceWindow>(`/servers/${serverId}/maintenance/${windowId}/start`, null,
    { params: notes ? { notes } : {} }).then(r => r.data)

export const finishMaintenance = (serverId: string, windowId: number, data: {
  findings?: string; actionsTaken?: string; notes?: string
}) => api.post<MaintenanceWindow>(`/servers/${serverId}/maintenance/${windowId}/finish`, data).then(r => r.data)

export const cancelMaintenance = (serverId: string, windowId: number) =>
  api.post<MaintenanceWindow>(`/servers/${serverId}/maintenance/${windowId}/cancel`).then(r => r.data)

// Users
export const getUsers = () =>
  api.get<UserSummaryDto[]>('/users').then(r => r.data)

export const getRoles = () =>
  api.get<string[]>('/users/roles').then(r => r.data)

export const createUser = (data: {
  username: string; email: string; password: string
  fullName?: string; department?: string; roles?: string[]
}) => api.post<UserSummaryDto>('/users', data).then(r => r.data)

export const updateUserRoles = (id: string, roles: string[]) =>
  api.put<UserSummaryDto>(`/users/${id}/roles`, { roles }).then(r => r.data)

export const activateUser = (id: string) =>
  api.put<UserSummaryDto>(`/users/${id}/activate`).then(r => r.data)

export const deactivateUser = (id: string) =>
  api.put<UserSummaryDto>(`/users/${id}/deactivate`).then(r => r.data)

// Resource Requests
export const getRequests = () =>
  api.get<Page<ResourceRequest>>('/requests').then(r => r.data.content ?? [])

export const getMyRequests = () =>
  api.get<Page<ResourceRequest>>('/requests/mine').then(r => r.data.content ?? [])

export const getRequest = (id: string) =>
  api.get<ResourceRequest>(`/requests/${id}`).then(r => r.data)

export const submitRequest = (data: Record<string, unknown>) =>
  api.post<ResourceRequest>('/requests', data).then(r => r.data)

export const requestAction = (id: string, action: string, reason?: string) =>
  api.post<ResourceRequest>(`/requests/${id}/actions`, { action, reason }).then(r => r.data)

// Virtual Machines
export const getVms = (params?: { physicalServerId?: string; status?: string }) =>
  api.get<Page<VmDto>>('/vms', { params }).then(r => r.data)

export const getVm = (id: string) =>
  api.get<VmDto>(`/vms/${id}`).then(r => r.data)

export const getMyVms = () =>
  api.get<VmDto[]>('/vms/mine').then(r => r.data)

export const createVm = (data: Record<string, unknown>) =>
  api.post<VmDto>('/vms', data).then(r => r.data)

export const updateVm = (id: string, data: Record<string, unknown>) =>
  api.patch<VmDto>(`/vms/${id}`, data).then(r => r.data)

export const vmLifecycle = (id: string, action: string, notes?: string) =>
  api.post<VmDto>(`/vms/${id}/lifecycle`, { action, notes }).then(r => r.data)

export const getVmAccess = (id: string) =>
  api.get<VmAccessGrant[]>(`/vms/${id}/access`).then(r => r.data)

export const grantVmAccess = (id: string, userId: string, accessRole: string) =>
  api.post<VmAccessGrant>(`/vms/${id}/access`, { userId, accessRole }).then(r => r.data)

export const revokeVmAccess = (id: string, userId: string) =>
  api.delete(`/vms/${id}/access/${userId}`)

export const getVmMetrics = (id: string, limit = 10) =>
  api.get<VmMetric[]>(`/vms/${id}/metrics`, { params: { limit } }).then(r => r.data)

export const getVmLifecycleHistory = (id: string) =>
  api.get<VmLifecycleEvent[]>(`/vms/${id}/lifecycle`).then(r => r.data)

export const getContainerConfig = (id: string) =>
  api.get<ContainerConfig>(`/vms/${id}/container-config`).then(r => r.data)

export const setContainerConfig = (id: string, data: {
  imageName: string; imageTag?: string; portMappings?: string; envVars?: string
  volumes?: string; restartPolicy?: string; networkMode?: string; resourceLimits?: string
}) => api.put<ContainerConfig>(`/vms/${id}/container-config`, data).then(r => r.data)

// Procurement
export const getSuppliers = () =>
  api.get<Supplier[]>('/procurement/suppliers').then(r => r.data)

export const createSupplier = (data: Record<string, unknown>) =>
  api.post<Supplier>('/procurement/suppliers', data).then(r => r.data)

export const getOffers = (requestId?: string) =>
  api.get<Offer[]>('/procurement/offers', { params: requestId ? { requestId } : {} }).then(r => r.data)

export const createOffer = (data: Record<string, unknown>) =>
  api.post<Offer>('/procurement/offers', data).then(r => r.data)

export const markOfferPreferred = (id: number) =>
  api.post<Offer>(`/procurement/offers/${id}/mark-preferred`).then(r => r.data)

export const getOrders = () =>
  api.get<Page<PurchaseOrder>>('/procurement/orders').then(r => r.data.content ?? [])

export const createOrder = (data: Record<string, unknown>) =>
  api.post<PurchaseOrder>('/procurement/orders', data).then(r => r.data)

export const orderApproval = (id: string, action: string, reason?: string, totpCode?: string) =>
  api.post<PurchaseOrder>(`/procurement/orders/${id}/approval`, { action, reason, totpCode }).then(r => r.data)

export const uploadOfferPdf = async (offerId: number, file: File) => {
  const form = new FormData()
  form.append('file', file)
  return api.post<Offer>(`/procurement/offers/${offerId}/pdf`, form, {
    headers: { 'Content-Type': 'multipart/form-data' },
  }).then(r => r.data)
}

export const downloadOfferPdf = async (offerId: number) => {
  const response = await api.get(`/procurement/offers/${offerId}/pdf`, { responseType: 'blob' })
  const url = window.URL.createObjectURL(new Blob([response.data]))
  const a = document.createElement('a')
  a.href = url
  a.download = `offer-${offerId}.pdf`
  a.click()
  window.URL.revokeObjectURL(url)
}

export const downloadOrderPdf = async (orderId: string) => {
  const response = await api.get(`/procurement/orders/${orderId}/pdf`, { responseType: 'blob' })
  const url = URL.createObjectURL(response.data)
  const a = document.createElement('a')
  a.href = url
  a.download = `order-${orderId}.pdf`
  a.click()
  URL.revokeObjectURL(url)
}

// Security audit
export const getSecurityAudit = (days = 30) =>
  api.get<SecurityAuditReport>('/security/audit', { params: { days } }).then(r => r.data)

export const getAuditEvents = (params: {
  days?: number; entityType?: string; action?: string; page?: number; size?: number
} = {}) =>
  api.get<Page<AuditEvent>>('/security/audit/events', { params }).then(r => r.data)

export const resumeAllVms = (serverId: string) =>
  api.post(`/servers/${serverId}/vms/resume-all`)

// Server picture
export const uploadServerPicture = (serverId: string, file: File) => {
  const form = new FormData()
  form.append('file', file)
  return api.post(`/servers/${serverId}/picture`, form, {
    headers: { 'Content-Type': 'multipart/form-data' },
  })
}

export const deleteServerPicture = (serverId: string) =>
  api.delete(`/servers/${serverId}/picture`)

// Repair costs
export const getRepairCosts = (serverId: string) =>
  api.get<RepairCostDto[]>(`/servers/${serverId}/repair-costs`).then(r => r.data)

export const recordRepairCost = (serverId: string, data: Record<string, unknown>) =>
  api.post<RepairCostDto>(`/servers/${serverId}/repair-costs`, data).then(r => r.data)

// Notifications
export const getNotifications = () =>
  api.get<NotificationDto[]>('/notifications').then(r => r.data)

export const getUnreadCount = () =>
  api.get<{ count: number }>('/notifications/unread-count').then(r => r.data)

export const markNotificationRead = (id: number) =>
  api.post(`/notifications/${id}/read`)

export const markAllNotificationsRead = () =>
  api.post('/notifications/read-all')

export const importServers = (file: File) => {
  const fd = new FormData(); fd.append('file', file)
  return api.post<import('@/types').BulkImportResult>('/servers/import', fd).then(r => r.data)
}

export const importVms = (file: File) => {
  const fd = new FormData(); fd.append('file', file)
  return api.post<import('@/types').BulkImportResult>('/vms/import', fd).then(r => r.data)
}

export const getAllServers = (size = 9999) =>
  api.get<import('@/types').Page<import('@/types').ServerSummary>>(`/servers?size=${size}`).then(r => r.data.content ?? [])

export const getAllVms = (size = 9999) =>
  api.get<import('@/types').Page<import('@/types').VmDto>>(`/vms?size=${size}`).then(r => r.data.content ?? [])
