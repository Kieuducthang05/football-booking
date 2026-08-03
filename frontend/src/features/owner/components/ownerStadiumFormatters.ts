import type {
  OwnerFieldType,
  OwnerStadiumStatus,
} from '../types/ownerStadium'

export const stadiumStatusLabels: Record<OwnerStadiumStatus, string> = {
  DRAFT: 'Bản nháp',
  PENDING_APPROVAL: 'Chờ duyệt (dữ liệu cũ)',
  ACTIVE: 'Đang hoạt động',
  INACTIVE: 'Ngừng hoạt động',
  REJECTED: 'Bị từ chối',
}

export const fieldTypeLabels: Record<OwnerFieldType, string> = {
  FIVE_A_SIDE: 'Sân 5 người',
  SEVEN_A_SIDE: 'Sân 7 người',
  ELEVEN_A_SIDE: 'Sân 11 người',
}

export function formatStadiumAddress({
  address,
  ward,
  district,
  city,
}: {
  address: string
  ward?: string | null
  district?: string | null
  city: string
}) {
  return [address, ward, district, city].filter(Boolean).join(', ')
}
