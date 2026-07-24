import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'

import {
  createFieldPrice,
  deleteFieldPrice,
  getFieldPrices,
  getOwnerOperatingHours,
  replaceOwnerOperatingHours,
  updateFieldPrice,
} from '../api/ownerPricingApi'
import type {
  UpdateOperatingHoursRequest,
  UpsertFieldPriceRequest,
} from '../types/ownerPricing'

export const ownerPricingQueryKeys = {
  all: ['owner-pricing'] as const,
  hours: (stadiumId: number) => [
    ...ownerPricingQueryKeys.all,
    'operating-hours',
    stadiumId,
  ] as const,
  prices: (fieldId: number) => [
    ...ownerPricingQueryKeys.all,
    'field-prices',
    fieldId,
  ] as const,
}

function isValidId(value: number | undefined): value is number {
  return value !== undefined && Number.isSafeInteger(value) && value > 0
}

export function useOwnerOperatingHours(stadiumId: number | undefined) {
  return useQuery({
    queryKey: ownerPricingQueryKeys.hours(stadiumId ?? 0),
    queryFn: () => getOwnerOperatingHours(stadiumId as number),
    enabled: isValidId(stadiumId),
  })
}

export function useSaveOwnerOperatingHours(stadiumId: number) {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: (payload: UpdateOperatingHoursRequest) => (
      replaceOwnerOperatingHours(stadiumId, payload)
    ),
    onSuccess: async (hours) => {
      queryClient.setQueryData(ownerPricingQueryKeys.hours(stadiumId), hours)
      await queryClient.invalidateQueries({
        queryKey: ownerPricingQueryKeys.hours(stadiumId),
      })
    },
  })
}

export function useFieldPrices(fieldId: number | undefined) {
  return useQuery({
    queryKey: ownerPricingQueryKeys.prices(fieldId ?? 0),
    queryFn: () => getFieldPrices(fieldId as number),
    enabled: isValidId(fieldId),
  })
}

export function useCreateFieldPrice(fieldId: number) {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: (payload: UpsertFieldPriceRequest) => (
      createFieldPrice(fieldId, payload)
    ),
    onSuccess: async () => {
      await queryClient.invalidateQueries({
        queryKey: ownerPricingQueryKeys.prices(fieldId),
      })
    },
  })
}

export function useUpdateFieldPrice(fieldId: number) {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: ({
      priceId,
      payload,
    }: {
      priceId: number
      payload: UpsertFieldPriceRequest
    }) => updateFieldPrice(priceId, payload),
    onSuccess: async () => {
      await queryClient.invalidateQueries({
        queryKey: ownerPricingQueryKeys.prices(fieldId),
      })
    },
  })
}

export function useDeleteFieldPrice(fieldId: number) {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: (priceId: number) => deleteFieldPrice(priceId),
    onSuccess: async () => {
      await queryClient.invalidateQueries({
        queryKey: ownerPricingQueryKeys.prices(fieldId),
      })
    },
  })
}
