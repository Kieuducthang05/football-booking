import type { EvidenceCategory } from '../types/stadiumApplicationTypes'

export const evidenceCategoryLabels: Record<EvidenceCategory, string> = {
  BUSINESS_LICENSE: 'Giấy phép kinh doanh',
  FIELD_OWNERSHIP: 'Giấy tờ sở hữu sân',
  LEASE_CONTRACT: 'Hợp đồng thuê địa điểm',
  IDENTITY_DOCUMENT: 'Giấy tờ người đại diện',
  FIELD_PHOTO: 'Ảnh thực tế sân',
  OTHER: 'Tài liệu khác',
}

export const evidenceCategories = Object.keys(evidenceCategoryLabels) as EvidenceCategory[]
