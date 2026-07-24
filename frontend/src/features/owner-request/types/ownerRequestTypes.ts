export type OwnerRequestStatus = 'PENDING' | 'APPROVED' | 'REJECTED' | 'CANCELLED'

export interface OwnerRequestResponse {
  id: number
  userId: number
  businessName: string
  contactPhone: string
  verificationDocuments: string[]
  status: OwnerRequestStatus
  reviewedBy?: number | null
  reviewedAt?: string | null
  rejectionReason?: string | null
  createdAt: string
  updatedAt: string
}

export interface CreateOwnerRequestRequest {
  businessName: string
  contactPhone: string
  verificationDocuments: string[]
}
