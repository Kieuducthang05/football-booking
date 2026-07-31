import { z } from 'zod'

import type {
  OwnerField,
  OwnerStadium,
  UpdateOwnerStadiumRequest,
  UpsertOwnerFieldRequest,
} from './types/ownerStadium'

function coordinateSchema(label: string, minimum: number, maximum: number) {
  return z.string()
    .trim()
	.refine((value) => value === '' || Number.isFinite(Number(value)), `${label} phải là một số hợp lệ.`)
    .refine(
      (value) => {
		if (value === '') return true
        const coordinate = Number(value)
        return Number.isFinite(coordinate)
          && coordinate >= minimum
          && coordinate <= maximum
      },
      `${label} phải nằm trong khoảng ${minimum} đến ${maximum}.`,
    )
}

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
  latitude: coordinateSchema('Vĩ độ', -90, 90),
  longitude: coordinateSchema('Kinh độ', -180, 180),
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
	...(values.latitude ? { latitude: Number(values.latitude) } : {}),
	...(values.longitude ? { longitude: Number(values.longitude) } : {}),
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
	latitude: stadium.latitude == null ? '' : String(stadium.latitude),
	longitude: stadium.longitude == null ? '' : String(stadium.longitude),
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
  capacity: z.string()
    .trim()
    .refine(
      (value) => value === '' || /^[1-9]\d*$/.test(value),
      'Sức chứa phải là số nguyên dương.',
    )
    .refine(
      (value) => value === '' || Number(value) <= 2_147_483_647,
      'Sức chứa quá lớn.',
    ),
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
    capacity: values.capacity ? Number(values.capacity) : undefined,
    description: optionalText(values.description),
  }
}

export function toFieldFormValues(field: OwnerField): FieldFormValues {
  return {
    name: field.name,
    fieldType: field.fieldType,
    surfaceType: field.surfaceType ?? '',
    capacity: field.capacity === null || field.capacity === undefined
      ? ''
      : String(field.capacity),
    description: field.description ?? '',
  }
}
