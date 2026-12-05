// Core domain types matching Spring Boot DTOs

export type ServerStatus =
  | 'REQUESTED' | 'APPROVED' | 'ORDERED' | 'DELIVERED'
  | 'INSTALLED' | 'ACTIVE' | 'MAINTENANCE' | 'SUSPENDED' | 'DECOMMISSIONED'

export interface PhysicalServer {
  id: string
  hostname: string
  inventoryNumber: string | null
  accountingNumber: string | null
  serialNumber: string | null
  status: ServerStatus
  manufacturer: string | null
  model: string | null
  cpuSpecs: string | null
  ramGb: number | null
  cpuCores: number | null
  totalDiskGb: number | null
  diskSpecs: string | null
  gpuSpecs: string | null
  osHypervisor: string | null
  locationBuilding: string | null
  locationRoom: string | null
  rackName: string | null
  internalIp: string | null
  publicIp: string | null
  ipmiIp: string | null
  purchaseDate: string | null
  warrantyExpiryDate: string | null
  purchasePriceExclVat: number | null
  usefulLifeYears: number | null
  monthlyPowerCost: number | null
  supplierName: string | null
  annualDepreciation: number | null
  currentBookValue: number | null
  warrantyExpired: boolean
  invoiceUrl: string | null
  warrantyCardUrl: string | null
  remoteConsoleUrl: string | null
  monitoringUrl: string | null
  datasheetUrl: string | null
  pictureUrl: string | null
  notes: string | null
  createdAt: string
  updatedAt: string
}

export interface ServerSummary {
  id: string
  hostname: string
  inventoryNumber: string | null
  status: ServerStatus
  manufacturer: string | null
  model: string | null
  ramGb: number | null
  cpuCores?: number | null
  totalDiskGb?: number | null
  locationBuilding: string | null
  locationRoom: string | null
  warrantyExpired: boolean
  createdAt: string
}

export interface StatusTransition {
  id: number
  fromStatus: ServerStatus
  toStatus: ServerStatus
  triggerEvent: string
  triggeredBy: string | null
  mfaVerified: boolean
  notes: string | null
  createdAt: string
}

// Auth
export interface LoginRequest { username: string; password: string }
export interface LoginResponse {
  accessToken: string | null
  refreshToken: string | null
  mfaRequired: boolean
  userId: string | null
}
export interface AuthUser {
  id: string
  username: string
  email: string
  roles: string[]
  permissions: string[]
}

export interface UserSummaryDto {
  id: string
  username: string
  email: string
  fullName: string | null
  department: string | null
  active: boolean
  mfaEnabled: boolean
  roles: string[]
  lastLoginAt: string | null
  createdAt: string
}

// Monitoring
export interface VmMonitor {
  vmId: string
  vmName: string
  status: VmStatus
  assignedUser: string | null
  assignedProject: string | null
  cpuUsagePct: number | null
  ramUsagePct: number | null
  diskUsagePct: number | null
  networkRxMb: number | null
  networkTxMb: number | null
  metricsRecordedAt: string | null
}

export interface ServerMonitor {
  serverId: string
  hostname: string
  inventoryNumber: string | null
  status: ServerStatus
  locationBuilding: string | null
  locationRoom: string | null
  totalVms: number
  activeVms: number
  suspendedVms: number
  avgCpuPct: number | null
  avgRamPct: number | null
  avgDiskPct: number | null
  vms: VmMonitor[]
}

export interface FleetMonitor {
  totalServers: number
  activeServers: number
  serversInMaintenance: number
  suspendedServers: number
  totalVms: number
  activeVms: number
  suspendedVms: number
  fleetAvgCpuPct: number | null
  fleetAvgRamPct: number | null
  fleetAvgDiskPct: number | null
  vmsWithNoMetrics: number
  generatedAt: string
  servers: ServerMonitor[]
}

// Depreciation
export interface DepreciationReport {
  serverId: string
  hostname: string
  inventoryNumber: string | null
  accountingNumber: string | null
  purchaseDate: string | null
  purchasePriceExclVat: number | null
  usefulLifeYears: number | null
  annualDepreciation: number | null
  monthlyDepreciation: number | null
  accumulatedDepreciation: number | null
  currentBookValue: number | null
  fullyDepreciated: boolean
  fullyDepreciatedOn: string | null
  daysInService: number
  percentDepreciated: number
  monthlyPowerCost: number | null
  totalPowerCostToDate: number | null
  totalRepairCostsToDate: number | null
  totalCostOfOwnershipToDate: number | null
}

export interface DepreciationScheduleEntry {
  year: number
  month: number
  periodStart: string
  depreciation: number
  accumulatedDepreciation: number
  bookValueAtEnd: number
}

export interface DepreciationDetail {
  summary: DepreciationReport
  schedule: DepreciationScheduleEntry[]
}

// Maintenance
export interface MaintenanceWindow {
  id: number
  serverId: string
  serverHostname: string
  maintenanceType: string
  description: string | null
  scheduledStart: string
  scheduledEnd: string | null
  actualStart: string | null
  actualEnd: string | null
  status: string
  technicianUsername: string | null
  externalTicketRef: string | null
  findings: string | null
  actionsTaken: string | null
  createdBy: string | null
  createdAt: string
  updatedAt: string
}

// Resource Requests
export type RequestStatus = 'DRAFT' | 'SUBMITTED' | 'REVIEWING' | 'APPROVED' | 'REJECTED' | 'CANCELLED' | 'FULFILLED'
export type RequestPriority = 'LOW' | 'MEDIUM' | 'HIGH' | 'CRITICAL'
export interface ResourceRequest {
  id: string
  requesterUsername: string
  requesterFullName?: string | null
  department?: string | null
  purpose: string
  requiredCpu?: number | null
  requiredRamGb?: number | null
  requiredDiskGb?: number | null
  expectedUsers?: number | null
  priority?: RequestPriority | null
  justification?: string | null
  periodStart?: string | null
  periodEnd?: string | null
  status: RequestStatus
  approvalHistory?: unknown
  createdAt: string
  updatedAt?: string | null
}

export interface Page<T> {
  content: T[]
  // Spring Boot 3.x nests pagination metadata under "page"
  page?: { totalElements: number; totalPages: number; number: number; size: number }
  // keep flat fields for backwards compat (some endpoints still return flat)
  totalElements?: number
  totalPages?: number
  number?: number
  size?: number
}

// Virtual Machines
export type VmStatus = 'CREATING' | 'ACTIVE' | 'SUSPENDED' | 'DELETED'
export type VmType   = 'VM' | 'DOCKER_CONTAINER'

export interface VmDto {
  id: string
  physicalServerId: string
  physicalServerHostname: string
  name: string
  type: VmType
  status: VmStatus
  vcpuCount: number
  ramGb: number
  diskGb: number
  vgpuCount: number | null
  assignedUsername: string | null
  assignedProject: string | null
  periodStart: string | null
  periodEnd: string | null
  osImage: string | null
  resourceRequestId: string | null
  notes: string | null
  createdAt: string
  updatedAt: string
}

export interface VmAccessGrant {
  id: number
  vmId: string
  userId: string
  username: string
  accessRole: string
  grantedBy: string
  grantedAt: string
}

// Server Documents
export interface ServerDocument {
  id: number
  originalName: string
  mimeType: string | null
  sizeBytes: number | null
  uploadedBy: string | null
  uploadedAt: string
}

// Delivery documents (invoices, CMR, etc. uploaded during DELIVER transition)
export interface DeliveryDocument {
  id: number
  docType: string
  fileUrl: string | null
  description: string | null
  uploadedBy: string | null
  uploadedAt: string
}

// Repair costs
export interface RepairCostDto {
  id: number
  repairDate: string
  amount: number
  description: string
  underWarranty: boolean
  recordedByUsername: string | null
  createdAt: string
}

// Hardware upgrade / replacement history
export interface HardwareHistory {
  id: number
  changeType: string
  component: string
  oldValue: string | null
  newValue: string | null
  cost: number | null
  performedBy: string | null
  performedAt: string
  notes: string | null
}

// Decommission
export interface DecommissionRecord {
  id: number
  serverId: string
  serverHostname: string
  reason: string
  vmDisposition: string
  targetServerId: string | null
  targetServerHostname: string | null
  vmsAffected: number
  decommissionedBy: string
  mfaVerified: boolean
  notes: string | null
  createdAt: string
}

// Warranty alert
export interface WarrantyAlert {
  serverId: string
  hostname: string
  inventoryNumber: string | null
  warrantyExpiryDate: string
  daysUntilExpiry: number
  expired: boolean
}

// Fleet depreciation summary
export interface FleetDepreciationSummary {
  totalServers: number
  totalOriginalValue: number | null
  totalCurrentBookValue: number | null
  totalAccumulatedDepreciation: number | null
  totalAnnualDepreciation: number | null
  totalMonthlyPowerCost: number | null
  totalCostOfOwnershipToDate: number | null
}

// Procurement
export type PurchaseOrderStatus = 'DRAFT' | 'PENDING_DEPT_APPROVAL' | 'DEPT_APPROVED' | 'PENDING_FINANCE_APPROVAL' | 'FINANCE_APPROVED' | 'ORDERED' | 'DELIVERED' | 'CANCELLED'
export interface Supplier { id: number; name: string; contactName?: string; email?: string; phone?: string; address?: string; website?: string; notes?: string; active: boolean; createdAt: string }
export interface Offer { id: number; resourceRequestId?: string; supplierId: number; supplierName?: string; productName: string; manufacturer?: string; model?: string; specs?: string; unitPriceExclVat: number; vatRate?: number; totalPriceInclVat?: number; deliveryPhase?: number; offerValidUntil?: string; offerExpired: boolean; offerPdfUrl?: string | null; preferred: boolean; notes?: string; createdAt: string }
export interface PurchaseOrder { id: string; resourceRequestId?: string; selectedOfferId?: number; selectedOfferProductName?: string; selectedSupplierName?: string; status: PurchaseOrderStatus; selectionRationale?: string; expectedDeliveryDate?: string; totalPriceExclVat?: number; budgetLine?: string; orderReference?: string; notes?: string; createdByUsername?: string; createdAt: string }

// VM metrics / lifecycle history / container config
export interface VmMetric {
  id: number
  cpuUsagePct: number | null
  ramUsagePct: number | null
  diskUsagePct: number | null
  networkRxMb: number | null
  networkTxMb: number | null
  recordedAt: string
}

export interface VmLifecycleEvent {
  id: number
  fromStatus: VmStatus | null
  toStatus: VmStatus
  triggerReason: string | null
  triggeredBy: string | null
  notes: string | null
  createdAt: string
}

export interface ContainerConfig {
  id: number | null
  imageName: string | null
  imageTag: string | null
  portMappings: string | null
  envVars: string | null
  volumes: string | null
  restartPolicy: string | null
  networkMode: string | null
  resourceLimits: string | null
  createdAt: string | null
  updatedAt: string | null
}

// Security audit
export interface SuspiciousEvent {
  id: number | null
  action: string
  entityType: string | null
  entityId: string | null
  performedBy: string | null
  ipAddress: string | null
  mfaVerified: boolean
  description: string | null
  occurredAt: string
}

export interface SecurityAuditReport {
  from: string
  to: string
  generatedAt: string
  totalLoginFailures: number
  loginFailuresLast24h: number
  topFailureIps: { ip: string; count: number }[]
  totalDecommissionEvents: number
  decommissionWithMfa: number
  financeApprovalsWithMfa: number
  totalPrivilegedOps: number
  recentSuspiciousEvents: SuspiciousEvent[]
}

export interface AuditEvent {
  id: number
  entityType: string
  entityId: string | null
  action: string
  performedBy: string | null
  ipAddress: string | null
  mfaVerified: boolean
  description: string | null
  occurredAt: string
}

export interface NotificationDto {
  id: number
  title: string
  message: string
  read: boolean
  createdAt: string
}

export interface BulkImportResult {
  created: number
  skipped: number
  errors: { row: number; message: string }[]
}
