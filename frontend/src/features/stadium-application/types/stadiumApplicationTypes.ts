export type StadiumApplicationStatus = 'PENDING' | 'APPROVED' | 'REJECTED' | 'CANCELLED'
export type EvidenceSourceType = 'FILE' | 'LINK'
export type EvidenceCategory =
  | 'BUSINESS_LICENSE'
  | 'FIELD_OWNERSHIP'
  | 'LEASE_CONTRACT'
  | 'IDENTITY_DOCUMENT'
  | 'FIELD_PHOTO'
  | 'OTHER'
export type EvidenceStatus = 'TEMPORARY' | 'ATTACHED' | 'DELETED'
export type UploadState = 'UPLOADING' | 'UPLOADED' | 'FAILED'

export interface StadiumApplicationEvidence {
  id?: number
  sourceType: EvidenceSourceType
  category: EvidenceCategory
  title?: string | null
  fileId?: number
  originalFileName?: string | null
  contentType?: string | null
  fileSize?: number | null
  externalUrl?: string | null
  status?: EvidenceStatus
  uploadState?: UploadState
  error?: string | null
}

export interface StadiumApplicationResponse {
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
  evidences?: StadiumApplicationEvidence[]
  status: StadiumApplicationStatus
  reviewedBy?: number | null
  reviewedAt?: string | null
  rejectionReason?: string | null
  createdAt: string
  updatedAt: string
}

export interface CreateStadiumApplicationRequest {
  businessName: string
  contactPhone: string
  representativeName?: string
  contactEmail?: string
  businessDescription?: string
  addressLine?: string
  ward?: string
  city?: string
  googleMapsUrl?: string
  locationNote?: string
  verificationDocuments: string[]
  evidences?: Array<{
    sourceType: EvidenceSourceType
    category: EvidenceCategory
    title?: string
    fileId?: number
    externalUrl?: string
  }>
}

export interface UploadStadiumApplicationEvidenceResponse {
  id: number
  sourceType: EvidenceSourceType
  category: EvidenceCategory
  title?: string | null
  originalFileName?: string | null
  contentType?: string | null
  fileSize?: number | null
  status: EvidenceStatus
  createdAt: string
}
