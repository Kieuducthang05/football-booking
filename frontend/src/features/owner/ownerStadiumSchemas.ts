import { z } from 'zod'

import type {
  OwnerField,
  OwnerStadium,
  UpdateOwnerStadiumRequest,
  UpsertOwnerFieldRequest,
} from './types/ownerStadium'

export const stadiumFormSchema = z.object({
  name: z.string()
    .trim()
    .min(1, 'Vui lòng nhập tên địa điểm.')
    .max(150, 'Tên địa điểm không được vượt quá 150 ký tự.'),
  description: z.string()
    .trim()
    .max(2000, 'Mô tả không được vượt quá 2.000 ký tự.'),
  address: z.string()
    .trim()
    .min(1, 'Vui lòng nhập địa chỉ.')
    .max(255, 'Địa chỉ không được vượt quá 255 ký tự.'),
  ward: z.string()
    .trim()
    .max(100, 'Phường/xã không được vượt quá 100 ký tự.'),
  city: z.string()
    .trim()
    .min(1, 'Vui lòng nhập tỉnh/thành phố.')
    .max(100, 'Tỉnh/thành phố không được vượt quá 100 ký tự.'),
  phone: z.string()
    .trim()
    .min(1, 'Vui lòng nhập số điện thoại.')
    .max(30, 'Số điện thoại không được vượt quá 30 ký tự.'),
})

export type StadiumFormValues = z.infer<typeof stadiumFormSchema>

function optionalText(value: string) {
  const normalized = value.trim()
  return normalized || undefined
}

function stadiumDetailsFromForm(
  values: StadiumFormValues,
): UpdateOwnerStadiumRequest {
  return {
    name: values.name.trim(),
    description: optionalText(values.description),
    address: values.address.trim(),
    ward: optionalText(values.ward),
    city: values.city.trim(),
    phone: values.phone.trim(),
  }
}

export function toUpdateOwnerStadiumRequest(
  values: StadiumFormValues,
): UpdateOwnerStadiumRequest {
  return stadiumDetailsFromForm(values)
}

export function toStadiumFormValues(stadium: OwnerStadium): StadiumFormValues {
  return {
    name: stadium.name,
    description: stadium.description ?? '',
    address: stadium.address,
    ward: stadium.ward ?? '',
    city: stadium.city,
    phone: stadium.phone,
  }
}

export const fieldFormSchema = z.object({
  name: z.string()
    .trim()
    .min(1, 'Vui lòng nhập tên sân.')
    .max(150, 'Tên sân không được vượt quá 150 ký tự.'),
  fieldType: z.enum(
    ['FIVE_A_SIDE', 'SEVEN_A_SIDE', 'ELEVEN_A_SIDE'],
    'Vui lòng chọn loại sân.',
  ),
  surfaceType: z.string()
    .trim()
    .max(100, 'Loại mặt sân không được vượt quá 100 ký tự.'),
  description: z.string()
    .trim()
    .max(2000, 'Mô tả không được vượt quá 2.000 ký tự.'),
})

export type FieldFormValues = z.infer<typeof fieldFormSchema>

export function toUpsertOwnerFieldRequest(
  values: FieldFormValues,
): UpsertOwnerFieldRequest {
  return {
    name: values.name.trim(),
    fieldType: values.fieldType,
    surfaceType: optionalText(values.surfaceType),
    description: optionalText(values.description),
  }
}

export function toFieldFormValues(field: OwnerField): FieldFormValues {
  return {
    name: field.name,
    fieldType: field.fieldType,
    surfaceType: field.surfaceType ?? '',
    description: field.description ?? '',
  }
}
