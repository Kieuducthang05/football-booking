import { z } from 'zod'

function isHttpUrl(value: string) {
  if (!value) return true

  try {
    const url = new URL(value)
    return url.protocol === 'http:' || url.protocol === 'https:'
  } catch {
    return false
  }
}

export const profileSchema = z.object({
  fullName: z.string()
    .trim()
    .min(2, 'Họ tên phải có ít nhất 2 ký tự.')
    .max(100, 'Họ tên không được vượt quá 100 ký tự.'),
  phone: z.string()
    .trim()
    .max(30, 'Số điện thoại không được vượt quá 30 ký tự.'),
  avatarUrl: z.string()
    .trim()
    .max(2048, 'Đường dẫn ảnh đại diện quá dài.')
    .refine(isHttpUrl, 'Ảnh đại diện phải là đường dẫn HTTP hoặc HTTPS hợp lệ.'),
})

export type ProfileFormValues = z.infer<typeof profileSchema>

export const changePasswordSchema = z.object({
  currentPassword: z.string()
    .min(1, 'Vui lòng nhập mật khẩu hiện tại.')
    .max(128, 'Mật khẩu hiện tại không được vượt quá 128 ký tự.'),
  newPassword: z.string()
    .min(8, 'Mật khẩu mới phải có ít nhất 8 ký tự.')
    .max(72, 'Mật khẩu mới không được vượt quá 72 ký tự.')
    .refine(
      (value) => new TextEncoder().encode(value).length <= 72,
      'Mật khẩu mới không được vượt quá 72 byte UTF-8.',
    ),
  confirmPassword: z.string().min(1, 'Vui lòng xác nhận mật khẩu mới.'),
}).refine((values) => values.newPassword === values.confirmPassword, {
  message: 'Mật khẩu xác nhận không khớp.',
  path: ['confirmPassword'],
})

export type ChangePasswordFormValues = z.infer<typeof changePasswordSchema>
