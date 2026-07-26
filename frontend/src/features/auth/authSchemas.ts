import { z } from 'zod'

export const loginSchema = z.object({
  email: z.string()
    .trim()
    .min(1, 'Vui lòng nhập email.')
    .max(254, 'Email không được vượt quá 254 ký tự.')
    .email('Email không đúng định dạng.'),
  password: z.string()
    .min(1, 'Vui lòng nhập mật khẩu.')
    .max(128, 'Mật khẩu không được vượt quá 128 ký tự.'),
})

export type LoginFormValues = z.infer<typeof loginSchema>

export const forgotPasswordSchema = z.object({
  email: z.string()
    .trim()
    .min(1, 'Vui lòng nhập email.')
    .max(254, 'Email không được vượt quá 254 ký tự.')
    .email('Email không đúng định dạng.'),
})

export type ForgotPasswordFormValues = z.infer<typeof forgotPasswordSchema>

export const resetPasswordSchema = z.object({
  code: z.string()
    .trim()
    .regex(/^[0-9]{6}$/, 'Mã xác nhận phải gồm đúng 6 chữ số.'),
  newPassword: z.string()
    .min(8, 'Mật khẩu phải có ít nhất 8 ký tự.')
    .max(72, 'Mật khẩu không được vượt quá 72 ký tự.'),
  confirmPassword: z.string().min(1, 'Vui lòng xác nhận mật khẩu.'),
}).refine((values) => values.newPassword === values.confirmPassword, {
  message: 'Mật khẩu xác nhận không khớp.',
  path: ['confirmPassword'],
})

export type ResetPasswordFormValues = z.infer<typeof resetPasswordSchema>

export const registerSchema = z.object({
  fullName: z.string()
    .trim()
    .min(2, 'Họ tên phải có ít nhất 2 ký tự.')
    .max(100, 'Họ tên không được vượt quá 100 ký tự.'),
  email: z.string()
    .trim()
    .min(1, 'Vui lòng nhập email.')
    .max(254, 'Email không được vượt quá 254 ký tự.')
    .email('Email không đúng định dạng.'),
  phone: z.string()
    .trim()
    .max(30, 'Số điện thoại không được vượt quá 30 ký tự.'),
  password: z.string()
    .min(8, 'Mật khẩu phải có ít nhất 8 ký tự.')
    .max(72, 'Mật khẩu không được vượt quá 72 ký tự.'),
  confirmPassword: z.string().min(1, 'Vui lòng xác nhận mật khẩu.'),
}).refine((values) => values.password === values.confirmPassword, {
  message: 'Mật khẩu xác nhận không khớp.',
  path: ['confirmPassword'],
})

export type RegisterFormValues = z.infer<typeof registerSchema>
