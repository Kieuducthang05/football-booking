import type { StadiumApplicationEvidence } from '../../stadium-application/types/stadiumApplicationTypes'

export type OwnerStadiumStatus =
  | 'DRAFT'
  | 'PENDING_APPROVAL'
  | 'ACTIVE'
  | 'INACTIVE'
  | 'REJECTED'

export type OwnerFieldStatus = 'ACTIVE' | 'INACTIVE'

export type OwnerFieldType =
  | 'FIVE_A_SIDE'
  | 'SEVEN_A_SIDE'
  | 'ELEVEN_A_SIDE'

export interface OwnerStadium {
  id: number
  ownerId: number
  name: string
  description?: string | null
  address: string
  ward?: string | null
  district?: string | null
  city: string
  phone: string
  representativeName?: string | null
  contactEmail?: string | null
  googleMapsUrl?: string | null
  locationNote?: string | null
  verificationDocuments?: string[]
  evidences?: StadiumApplicationEvidence[]
  status: OwnerStadiumStatus
  reviewedBy?: number | null
  reviewedAt?: string | null
  rejectionReason?: string | null
  sourceApplicationId?: number | null
  coverImageUrl?: string | null
  diagramImageUrl?: string | null
  createdAt: string
  updatedAt: string
}

export interface OwnerField {
  id: number
  stadiumId: number
  name: string
  fieldType: OwnerFieldType
  surfaceType?: string | null
  description?: string | null
  status: OwnerFieldStatus
  createdAt: string
  updatedAt: string
}

export interface UpdateOwnerStadiumRequest {
  name: string
  description?: string
  address: string
  ward?: string
  city: string
  phone: string
}

export interface UpsertOwnerFieldRequest {
  name: string
  fieldType: OwnerFieldType
  surfaceType?: string
  description?: string
}
