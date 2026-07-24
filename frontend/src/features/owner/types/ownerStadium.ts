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
  district: string
  city: string
  latitude: number
  longitude: number
  phone: string
  status: OwnerStadiumStatus
  createdAt: string
  updatedAt: string
}

export interface OwnerField {
  id: number
  stadiumId: number
  name: string
  fieldType: OwnerFieldType
  surfaceType?: string | null
  capacity?: number | null
  description?: string | null
  status: OwnerFieldStatus
  createdAt: string
  updatedAt: string
}

export interface CreateOwnerStadiumRequest {
  name: string
  description?: string
  address: string
  ward?: string
  district: string
  city: string
  latitude: number
  longitude: number
  phone: string
  status: Extract<OwnerStadiumStatus, 'DRAFT' | 'PENDING_APPROVAL'>
}

export type UpdateOwnerStadiumRequest = Omit<
  CreateOwnerStadiumRequest,
  'status'
>

export interface UpsertOwnerFieldRequest {
  name: string
  fieldType: OwnerFieldType
  surfaceType?: string
  capacity?: number
  description?: string
}
