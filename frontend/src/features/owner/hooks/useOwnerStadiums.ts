import { useQuery, useQueryClient } from '@tanstack/react-query'
import { useSessionMutation as useMutation } from '../../../api/useSessionMutation'

import {
  changeOwnerFieldStatus,
  changeOwnerStadiumStatus,
  createOwnerField,
  deactivateOwnerField,
  deactivateOwnerStadium,
  getOwnerFields,
  getOwnerStadium,
  getOwnerStadiums,
  removeOwnerStadiumCoverImage,
  removeOwnerStadiumDiagram,
  replaceOwnerStadiumCoverImage,
  replaceOwnerStadiumDiagram,
  updateOwnerField,
  updateOwnerStadium,
} from '../api/ownerStadiumApi'
import type {
  OwnerFieldStatus,
  OwnerStadiumStatus,
  UpdateOwnerStadiumRequest,
  UpsertOwnerFieldRequest,
} from '../types/ownerStadium'

export const ownerStadiumQueryKeys = {
  all: ['owner-stadiums'] as const,
  list: () => [...ownerStadiumQueryKeys.all, 'list'] as const,
  detail: (stadiumId: number) => [
    ...ownerStadiumQueryKeys.all,
    'detail',
    stadiumId,
  ] as const,
  fields: (stadiumId: number) => [
    ...ownerStadiumQueryKeys.all,
    'fields',
    stadiumId,
  ] as const,
}

function useInvalidateOwnerData() {
  const queryClient = useQueryClient()

  return async () => {
    await Promise.all([
      queryClient.invalidateQueries({ queryKey: ownerStadiumQueryKeys.all }),
      queryClient.invalidateQueries({ queryKey: ['owner-dashboard'] }),
      queryClient.invalidateQueries({ queryKey: ['public-stadiums'] }),
    ])
  }
}

export function useReplaceOwnerStadiumCoverImage(stadiumId: number) {
  const queryClient = useQueryClient()
  const invalidateOwnerData = useInvalidateOwnerData()

  return useMutation({
    mutationFn: (image: File) => replaceOwnerStadiumCoverImage(stadiumId, image),
    onSuccess: async (stadium) => {
      queryClient.setQueryData(ownerStadiumQueryKeys.detail(stadium.id), stadium)
      await invalidateOwnerData()
    },
  })
}

export function useRemoveOwnerStadiumCoverImage(stadiumId: number) {
  const invalidateOwnerData = useInvalidateOwnerData()

  return useMutation({
    mutationFn: () => removeOwnerStadiumCoverImage(stadiumId),
    onSuccess: invalidateOwnerData,
  })
}

export function useReplaceOwnerStadiumDiagram(stadiumId: number) {
  const queryClient = useQueryClient()
  const invalidateOwnerData = useInvalidateOwnerData()

  return useMutation({
    mutationFn: (image: File) => replaceOwnerStadiumDiagram(stadiumId, image),
    onSuccess: async (stadium) => {
      queryClient.setQueryData(ownerStadiumQueryKeys.detail(stadium.id), stadium)
      await invalidateOwnerData()
    },
  })
}

export function useRemoveOwnerStadiumDiagram(stadiumId: number) {
  const invalidateOwnerData = useInvalidateOwnerData()

  return useMutation({
    mutationFn: () => removeOwnerStadiumDiagram(stadiumId),
    onSuccess: invalidateOwnerData,
  })
}

export function useOwnerStadiums() {
  return useQuery({
    queryKey: ownerStadiumQueryKeys.list(),
    queryFn: getOwnerStadiums,
  })
}

export function useOwnerStadium(stadiumId: number | undefined) {
  return useQuery({
    queryKey: ownerStadiumQueryKeys.detail(stadiumId ?? 0),
    queryFn: () => getOwnerStadium(stadiumId as number),
    enabled: stadiumId !== undefined
      && Number.isSafeInteger(stadiumId)
      && stadiumId > 0,
  })
}

export function useOwnerFields(stadiumId: number | undefined) {
  return useQuery({
    queryKey: ownerStadiumQueryKeys.fields(stadiumId ?? 0),
    queryFn: () => getOwnerFields(stadiumId as number),
    enabled: stadiumId !== undefined
      && Number.isSafeInteger(stadiumId)
      && stadiumId > 0,
  })
}

export function useUpdateOwnerStadium(stadiumId: number) {
  const queryClient = useQueryClient()
  const invalidateOwnerData = useInvalidateOwnerData()

  return useMutation({
    mutationFn: (payload: UpdateOwnerStadiumRequest) => (
      updateOwnerStadium(stadiumId, payload)
    ),
    onSuccess: async (stadium) => {
      queryClient.setQueryData(ownerStadiumQueryKeys.detail(stadium.id), stadium)
      await invalidateOwnerData()
    },
  })
}

export function useChangeOwnerStadiumStatus(stadiumId: number) {
  const queryClient = useQueryClient()
  const invalidateOwnerData = useInvalidateOwnerData()

  return useMutation({
    mutationFn: (status: OwnerStadiumStatus) => (
      changeOwnerStadiumStatus(stadiumId, status)
    ),
    onSuccess: async (stadium) => {
      queryClient.setQueryData(ownerStadiumQueryKeys.detail(stadium.id), stadium)
      await invalidateOwnerData()
    },
  })
}

export function useDeactivateOwnerStadium(stadiumId: number) {
  const invalidateOwnerData = useInvalidateOwnerData()

  return useMutation({
    mutationFn: () => deactivateOwnerStadium(stadiumId),
    onSuccess: invalidateOwnerData,
  })
}

export function useCreateOwnerField(stadiumId: number) {
  const invalidateOwnerData = useInvalidateOwnerData()

  return useMutation({
    mutationFn: (payload: UpsertOwnerFieldRequest) => (
      createOwnerField(stadiumId, payload)
    ),
    onSuccess: invalidateOwnerData,
  })
}

export function useUpdateOwnerField() {
  const invalidateOwnerData = useInvalidateOwnerData()

  return useMutation({
    mutationFn: ({
      fieldId,
      payload,
    }: {
      fieldId: number
      payload: UpsertOwnerFieldRequest
    }) => updateOwnerField(fieldId, payload),
    onSuccess: invalidateOwnerData,
  })
}

export function useChangeOwnerFieldStatus() {
  const invalidateOwnerData = useInvalidateOwnerData()

  return useMutation({
    mutationFn: ({
      fieldId,
      status,
    }: {
      fieldId: number
      status: OwnerFieldStatus
    }) => changeOwnerFieldStatus(fieldId, status),
    onSuccess: invalidateOwnerData,
  })
}

export function useDeactivateOwnerField() {
  const invalidateOwnerData = useInvalidateOwnerData()

  return useMutation({
    mutationFn: (fieldId: number) => deactivateOwnerField(fieldId),
    onSuccess: invalidateOwnerData,
  })
}
