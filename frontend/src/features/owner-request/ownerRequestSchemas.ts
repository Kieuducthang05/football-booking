import { z } from 'zod'

import type { CreateOwnerRequestRequest, OwnerEvidence } from './types/ownerRequestTypes'

const requiredText = (label: string, min: number, max: number) => z.string()
  .trim()
  .min(min, `${label} phải có ít nhất ${min} ký tự.`)
  .max(max, `${label} không được vượt quá ${max} ký tự.`)

const googleMapsHosts = new Set([
  'maps.app.goo.gl',
  'maps.google.com',
  'www.google.com',
])

export const createOwnerRequestSchema = z.object({
  businessName: requiredText('Tên cơ sở kinh doanh', 2, 150),
  representativeName: requiredText('Tên người đại diện', 2, 100),
  contactPhone: z.string()
    .trim()
    .min(8, 'Vui lòng nhập số điện thoại liên hệ hợp lệ.')
    .max(30, 'Số điện thoại không được vượt quá 30 ký tự.')
    .regex(/^[+()\d.\s-]+$/, 'Số điện thoại chỉ được chứa chữ số và các ký tự + ( ) . -'),
  contactEmail: z.string()
    .trim()
    .min(1, 'Vui lòng nhập email liên hệ.')
    .email('Email liên hệ không đúng định dạng.')
    .max(150, 'Email liên hệ không được vượt quá 150 ký tự.'),
  businessDescription: z.string()
    .trim()
    .max(1000, 'Mô tả cơ sở không được vượt quá 1.000 ký tự.'),
  addressLine: requiredText('Địa chỉ cụ thể', 5, 255),
  ward: requiredText('Phường hoặc xã', 2, 100),
  district: requiredText('Quận hoặc huyện', 2, 100),
  city: requiredText('Tỉnh hoặc thành phố', 2, 100),
  googleMapsUrl: z.string()
    .trim()
    .min(1, 'Vui lòng nhập đường dẫn Google Maps.')
    .refine((value) => {
      try {
        const url = new URL(value)
        return url.protocol === 'https:' && googleMapsHosts.has(url.hostname.toLowerCase())
      } catch {
        return false
      }
    }, 'Đường dẫn phải là URL HTTPS hợp lệ của Google Maps.'),
  locationNote: z.string()
    .trim()
    .max(500, 'Ghi chú đường đi không được vượt quá 500 ký tự.'),
})

export type CreateOwnerRequestFormValues = z.infer<typeof createOwnerRequestSchema>

export function toCreateOwnerRequestPayload(
  values: CreateOwnerRequestFormValues,
  evidences: OwnerEvidence[],
): CreateOwnerRequestRequest {
  const payload: CreateOwnerRequestRequest = {
    businessName: values.businessName.trim(),
    representativeName: values.representativeName.trim(),
    contactPhone: values.contactPhone.trim(),
    contactEmail: values.contactEmail.trim(),
    addressLine: values.addressLine.trim(),
    ward: values.ward.trim(),
    district: values.district.trim(),
    city: values.city.trim(),
    googleMapsUrl: values.googleMapsUrl.trim(),
    verificationDocuments: [],
    evidences: evidences.map((item) => {
      const evidence = {
        sourceType: item.sourceType,
        category: item.category,
        ...(item.title?.trim() ? { title: item.title.trim() } : {}),
      }
      return item.sourceType === 'FILE'
        ? { ...evidence, fileId: item.fileId }
        : { ...evidence, externalUrl: item.externalUrl ?? undefined }
    }),
  }
  if (values.businessDescription.trim()) {
    payload.businessDescription = values.businessDescription.trim()
  }
  if (values.locationNote.trim()) {
    payload.locationNote = values.locationNote.trim()
  }
  return payload
}
