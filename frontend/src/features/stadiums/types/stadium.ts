export type FieldType = 'FIVE_A_SIDE' | 'SEVEN_A_SIDE' | 'ELEVEN_A_SIDE'

export type DayOfWeek =
  | 'MONDAY'
  | 'TUESDAY'
  | 'WEDNESDAY'
  | 'THURSDAY'
  | 'FRIDAY'
  | 'SATURDAY'
  | 'SUNDAY'

export interface StadiumSearchFilters {
  keyword?: string
  city?: string
  district?: string
  fieldType?: FieldType
  minPrice?: number
  maxPrice?: number
  page: number
  size: number
  sort: string
}

export interface PublicStadiumSummary {
  id: number
  name: string
  address?: string | null
  ward?: string | null
  district?: string | null
  city?: string | null
  latitude?: number | null
  longitude?: number | null
  phone?: string | null
  fieldTypes: FieldType[]
  minPrice?: number | null
}

export interface PageResponse<T> {
  content: T[]
  page: number
  size: number
  totalElements: number
  totalPages: number
  first: boolean
  last: boolean
}

export interface OperatingHours {
  stadiumId: number
  dayOfWeek: DayOfWeek
  openTime?: string | null
  closeTime?: string | null
  closed: boolean
}

export interface PublicField {
  id: number
  name: string
  fieldType: FieldType
  surfaceType?: string | null
  capacity?: number | null
  description?: string | null
  minPrice?: number | null
  maxPrice?: number | null
}

export interface PublicStadiumDetail {
  id: number
  name: string
  owner: {
    id: number
    fullName: string
    avatarUrl?: string | null
  }
  description?: string | null
  address?: string | null
  ward?: string | null
  district?: string | null
  city?: string | null
  latitude?: number | null
  longitude?: number | null
  phone?: string | null
  imageUrls: string[]
  operatingHours: OperatingHours[]
  fields: PublicField[]
  minPrice?: number | null
  maxPrice?: number | null
  averageRating?: number | null
  reviewCount?: number | null
}
