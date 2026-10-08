import { useQuery, useQueryClient } from '@tanstack/react-query'
import { useSessionMutation as useMutation } from '../../../api/useSessionMutation'

import {
  createSlotOverride,
  createSlotPlan,
  createSlotPlanVersion,
  copySlotPlan,
  deactivateSlotPlan,
  deleteSlotOverride,
  deleteSlotPlan,
  getSlotOverrides,
  getSlotPlan,
  getSlotPlans,
  previewSlotPlan,
  publishSlotPlan,
  updateSlotPlan,
} from '../api/ownerSlotPlanApi'
import type {
  CreateSlotPlanRequest,
  GenerateSlotPreviewRequest,
  UpdateSlotPlanRequest,
  UpsertSlotOverrideRequest,
} from '../types/ownerSlotPlan'

export const ownerSlotPlanKeys = {
  all: ['owner-slot-plans'] as const,
  list: (fieldId: number) => ['owner-slot-plans', fieldId] as const,
  detail: (fieldId: number, planId: number) => (
    ['owner-slot-plans', fieldId, planId] as const
  ),
  overrides: (fieldId: number, from: string, to: string) => (
    ['owner-slot-overrides', fieldId, from, to] as const
  ),
}

const validId = (id?: number): id is number => (
  id !== undefined && Number.isSafeInteger(id) && id > 0
)

export function useSlotPlans(fieldId?: number) {
  return useQuery({
    queryKey: ownerSlotPlanKeys.list(fieldId ?? 0),
    queryFn: () => getSlotPlans(fieldId as number),
    enabled: validId(fieldId),
  })
}

export function useSlotPlan(fieldId?: number, planId?: number) {
  return useQuery({
    queryKey: ownerSlotPlanKeys.detail(fieldId ?? 0, planId ?? 0),
    queryFn: () => getSlotPlan(fieldId as number, planId as number),
    enabled: validId(fieldId) && validId(planId),
  })
}

export function usePreviewSlotPlan(fieldId: number) {
  return useMutation({
    mutationFn: (payload: GenerateSlotPreviewRequest) => (
      previewSlotPlan(fieldId, payload)
    ),
  })
}

function useRefreshPlans(fieldId: number) {
  const queryClient = useQueryClient()
  return async () => {
    await queryClient.invalidateQueries({
      queryKey: ownerSlotPlanKeys.list(fieldId),
    })
  }
}

export function useCreateSlotPlan(fieldId: number) {
  const refresh = useRefreshPlans(fieldId)
  return useMutation({
    mutationFn: (payload: CreateSlotPlanRequest) => (
      createSlotPlan(fieldId, payload)
    ),
    onSuccess: refresh,
  })
}

export function useUpdateSlotPlan(fieldId: number) {
  const refresh = useRefreshPlans(fieldId)
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({
      planId,
      payload,
    }: {
      planId: number
      payload: UpdateSlotPlanRequest
    }) => updateSlotPlan(fieldId, planId, payload),
    onSuccess: async (plan) => {
      queryClient.setQueryData(
        ownerSlotPlanKeys.detail(fieldId, plan.id),
        plan,
      )
      await refresh()
    },
  })
}

export function usePublishSlotPlan(fieldId: number) {
  const refresh = useRefreshPlans(fieldId)
  return useMutation({
    mutationFn: (planId: number) => publishSlotPlan(fieldId, planId),
    onSuccess: refresh,
  })
}

export function useDeactivateSlotPlan(fieldId: number) {
  const refresh = useRefreshPlans(fieldId)
  return useMutation({
    mutationFn: ({ planId, version }: { planId: number; version: number }) => (
      deactivateSlotPlan(fieldId, planId, version)
    ),
    onSuccess: refresh,
  })
}

export function useDeleteSlotPlan(fieldId: number) {
  const refresh = useRefreshPlans(fieldId)
  return useMutation({
    mutationFn: (planId: number) => deleteSlotPlan(fieldId, planId),
    onSuccess: refresh,
  })
}

export function useCreateSlotPlanVersion(fieldId: number) {
  const refresh = useRefreshPlans(fieldId)
  return useMutation({
    mutationFn: ({
      planId,
      name,
      effectiveFrom,
    }: {
      planId: number
      name: string
      effectiveFrom: string
    }) => createSlotPlanVersion(fieldId, planId, name, effectiveFrom),
    onSuccess: refresh,
  })
}

export function useCopySlotPlan(fieldId: number) {
  const refresh = useRefreshPlans(fieldId)
  return useMutation({
    mutationFn: ({
      planId,
      name,
      effectiveFrom,
    }: {
      planId: number
      name: string
      effectiveFrom: string
    }) => copySlotPlan(fieldId, planId, name, effectiveFrom),
    onSuccess: refresh,
  })
}

export function useSlotOverrides(fieldId: number | undefined, from: string, to: string) {
  return useQuery({
    queryKey: ownerSlotPlanKeys.overrides(fieldId ?? 0, from, to),
    queryFn: () => getSlotOverrides(fieldId as number, from, to),
    enabled: validId(fieldId) && Boolean(from) && Boolean(to),
  })
}

export function useCreateSlotOverride(fieldId: number, from: string, to: string) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (payload: UpsertSlotOverrideRequest) => (
      createSlotOverride(fieldId, payload)
    ),
    onSuccess: async () => {
      await queryClient.invalidateQueries({
        queryKey: ownerSlotPlanKeys.overrides(fieldId, from, to),
      })
    },
  })
}

export function useDeleteSlotOverride(fieldId: number, from: string, to: string) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (overrideId: number) => deleteSlotOverride(fieldId, overrideId),
    onSuccess: async () => {
      await queryClient.invalidateQueries({
        queryKey: ownerSlotPlanKeys.overrides(fieldId, from, to),
      })
    },
  })
}
