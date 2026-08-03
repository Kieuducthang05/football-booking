export type AdminUserRole = 'CUSTOMER' | 'OWNER' | 'OWNER_STAFF' | 'ADMIN'
export type AdminUserStatus = 'ACTIVE' | 'BLOCKED' | 'DELETED'
export type AdminStadiumApplicationStatus = 'PENDING' | 'APPROVED' | 'REJECTED' | 'CANCELLED'
export type AdminStadiumStatus =
  | 'DRAFT'
  | 'PENDING_APPROVAL'
  | 'ACTIVE'
  | 'INACTIVE'
  | 'REJECTED'
export type AdminBookingStatus =
  | 'PENDING_PAYMENT'
  | 'PENDING_CONFIRMATION'
  | 'CONFIRMED'
  | 'COMPLETED'
  | 'CANCELLED'
  | 'REJECTED'
  | 'EXPIRED'

export interface AdminPage<TItem> {
  content: TItem[]
  page: number
  size: number
  totalElements: number
  totalPages: number
  first: boolean
  last: boolean
}

export interface AdminUser {
  id: number
  email: string
  phone?: string | null
  fullName: string
  role: AdminUserRole
  status: AdminUserStatus
  createdAt: string
  updatedAt: string
}

export interface AdminStadiumApplication {
  id: number
  userId: number
  applicantRole: 'CUSTOMER' | 'OWNER'
  businessName: string
  contactPhone: string
  representativeName?: string | null
  contactEmail?: string | null
  businessDescription?: string | null
  addressLine?: string | null
  ward?: string | null
  district?: string | null
  city?: string | null
  googleMapsUrl?: string | null
  locationNote?: string | null
  verificationDocuments: string[]
  evidences?: AdminStadiumApplicationEvidence[]
  status: AdminStadiumApplicationStatus
  reviewedBy?: number | null
  reviewedAt?: string | null
  rejectionReason?: string | null
  createdAt: string
  updatedAt: string
}

export interface AdminStadiumApplicationEvidence {
  id: number
  sourceType: 'FILE' | 'LINK'
  category: string
  title?: string | null
  originalFileName?: string | null
  contentType?: string | null
  fileSize?: number | null
  externalUrl?: string | null
  status: string
  createdAt: string
  attachedAt?: string | null
}

export interface AdminStadium {
  id: number
  ownerId: number
  name: string
  description?: string | null
  address: string
  ward?: string | null
  district: string
  city: string
	latitude?: number | null
	longitude?: number | null
  phone: string
	representativeName?: string | null
	contactEmail?: string | null
	googleMapsUrl?: string | null
	locationNote?: string | null
	verificationDocuments?: string[]
	evidences?: AdminStadiumApplicationEvidence[]
  status: AdminStadiumStatus
	reviewedBy?: number | null
	reviewedAt?: string | null
	rejectionReason?: string | null
	sourceApplicationId?: number | null
  createdAt: string
  updatedAt: string
}

export interface AdminBooking {
  id: number
  bookingCode: string
  customerId: number
  ownerId: number
  stadiumId: number
  fieldId: number
  bookingDate: string
  startTime: string
  endTime: string
  totalPrice: number
  status: AdminBookingStatus
  createdAt: string
  updatedAt: string
}

export interface AdminUserFilters {
  keyword?: string
  role?: AdminUserRole
  status?: AdminUserStatus
  page: number
  size: number
}

export interface AdminStadiumFilters {
  keyword?: string
  city?: string
  ownerId?: number
  status?: AdminStadiumStatus
  page: number
  size: number
}

export interface AdminBookingFilters {
  customerId?: number
  stadiumId?: number
  fieldId?: number
  date?: string
  status?: AdminBookingStatus
  page: number
  size: number
}
