import { z } from 'zod'

import type { CreateOwnerRequestRequest } from './types/ownerRequestTypes'

export const createOwnerRequestSchema = z.object({
  businessName: z.string()
    .trim()
    .min(2, 'Vui lòng nhập tên cơ sở kinh doanh (tối thiểu 2 ký tự).')
    .max(150, 'Tên cơ sở kinh doanh không được vượt quá 150 ký tự.'),
  contactPhone: z.string()
    .trim()
    .min(1, 'Vui lòng nhập số điện thoại liên hệ.')
    .max(30, 'Số điện thoại không được vượt quá 30 ký tự.'),
  verificationDocumentsText: z.string()
    .trim()
    .min(1, 'Vui lòng nhập ít nhất 1 đường dẫn giấy tờ/minh chứng.')
    .refine((val) => {
      const urls = val
        .split('\n')
        .map((u) => u.trim())
        .filter(Boolean)

      if (urls.length === 0) return false

      return urls.every((url) => {
        try {
          const parsed = new URL(url)
          return parsed.protocol === 'https:' && Boolean(parsed.hostname)
        } catch {
          return false
        }
      })
    }, 'Mỗi đường dẫn giấy tờ phải là URL HTTPS hợp lệ (ví dụ: https://example.com/doc.pdf).'),
})

export type CreateOwnerRequestFormValues = z.infer<typeof createOwnerRequestSchema>

export function toCreateOwnerRequestPayload(
  values: CreateOwnerRequestFormValues,
): CreateOwnerRequestRequest {
  const documents = values.verificationDocumentsText
    .split('\n')
    .map((url) => url.trim())
    .filter(Boolean)

  return {
    businessName: values.businessName.trim(),
    contactPhone: values.contactPhone.trim(),
    verificationDocuments: Array.from(new Set(documents)),
  }
}
