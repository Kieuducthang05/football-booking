import { z } from 'zod'

export const bookingContactSchema = z.object({
  contactName: z
    .string()
    .trim()
    .min(1, 'Vui lòng nhập tên người liên hệ.')
    .max(100, 'Tên người liên hệ không được vượt quá 100 ký tự.'),
  contactPhone: z
    .string()
    .trim()
    .min(1, 'Vui lòng nhập số điện thoại.')
    .regex(/^\+[1-9][0-9]{7,14}$/, 'Số điện thoại phải theo định dạng quốc tế, ví dụ +84901234567.'),
  notes: z
    .string()
    .trim()
    .max(1000, 'Ghi chú không được vượt quá 1000 ký tự.'),
})

export type BookingContactValues = z.infer<typeof bookingContactSchema>
