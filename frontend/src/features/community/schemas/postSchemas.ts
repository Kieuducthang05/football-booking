import { z } from 'zod'

export const POST_BODY_MAX_LENGTH = 5_000
export const POST_MEDIA_MAX_COUNT = 10
export const POST_MEDIA_MAX_SIZE = 5 * 1024 * 1024
export const POST_MEDIA_TYPES = ['image/jpeg', 'image/png', 'image/webp'] as const

export const postBodySchema = z.string()
  .trim()
  .max(POST_BODY_MAX_LENGTH, `Nội dung không được vượt quá ${POST_BODY_MAX_LENGTH} ký tự.`)

export const createPostSchema = z.object({
  body: postBodySchema,
  mediaFileIds: z.array(z.number().int().positive())
    .max(POST_MEDIA_MAX_COUNT, `Mỗi bài viết chỉ được có tối đa ${POST_MEDIA_MAX_COUNT} ảnh.`),
}).refine(
  ({ body, mediaFileIds }) => body.length > 0 || mediaFileIds.length > 0,
  { message: 'Hãy nhập nội dung hoặc chọn ít nhất một ảnh.' },
)

export const sharePostSchema = z.object({
  body: postBodySchema,
})

export function validatePostMedia(file: File) {
  if (file.size === 0) return 'Ảnh đã chọn không có nội dung.'
  if (file.size > POST_MEDIA_MAX_SIZE) return 'Mỗi ảnh không được vượt quá 5 MB.'
  if (!POST_MEDIA_TYPES.includes(file.type as (typeof POST_MEDIA_TYPES)[number])) {
    return 'Chỉ chấp nhận ảnh JPEG, PNG hoặc WEBP.'
  }
  return undefined
}
