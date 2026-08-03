import { useState } from 'react'

import { ConfirmDialog } from '../../../components/ui'
import {
  useChangeOwnerStadiumStatus,
  useDeactivateOwnerStadium,
} from '../hooks/useOwnerStadiums'
import type {
  OwnerStadium,
  OwnerStadiumStatus,
} from '../types/ownerStadium'

type StadiumAction = {
  label: string
  title: string
  message: string
  dangerous?: boolean
} & (
  | { type: 'status'; status: OwnerStadiumStatus }
  | { type: 'deactivate' }
)

function getStadiumAction(stadium: OwnerStadium): StadiumAction | null {
  switch (stadium.status) {
    case 'ACTIVE':
      return {
        type: 'deactivate',
        label: 'Vô hiệu hóa',
        title: 'Vô hiệu hóa địa điểm?',
        message: `“${stadium.name}” sẽ ngừng hoạt động. Dữ liệu không bị xóa và bạn có thể kích hoạt lại sau.`,
        dangerous: true,
      }
    case 'INACTIVE':
      return {
        type: 'status',
        status: 'ACTIVE',
        label: 'Kích hoạt lại',
        title: 'Kích hoạt lại địa điểm?',
        message: `“${stadium.name}” sẽ hoạt động trở lại ngay lập tức.`,
      }
    case 'DRAFT':
    case 'PENDING_APPROVAL':
    case 'REJECTED':
      return null
  }
}

interface StadiumStatusActionButtonProps {
  stadium: OwnerStadium
  onError: (message: string) => void
}

export function StadiumStatusActionButton({
  stadium,
  onError,
}: StadiumStatusActionButtonProps) {
  const [isConfirming, setIsConfirming] = useState(false)
  const statusMutation = useChangeOwnerStadiumStatus(stadium.id)
  const deactivateMutation = useDeactivateOwnerStadium(stadium.id)
  const action = getStadiumAction(stadium)
  const isPending = statusMutation.isPending || deactivateMutation.isPending

  const confirmAction = async () => {
    if (!action) return
    try {
      if (action.type === 'deactivate') {
        await deactivateMutation.mutateAsync()
      } else {
        await statusMutation.mutateAsync(action.status)
      }
      setIsConfirming(false)
    } catch (error) {
      setIsConfirming(false)
      onError(
        error instanceof Error
          ? error.message
          : 'Không thể thay đổi trạng thái địa điểm.',
      )
    }
  }

  if (!action) return null

  return (
    <>
      <button
        className={action.dangerous
          ? 'button button--danger-outline'
          : 'button button--secondary'}
        type="button"
        disabled={isPending}
        onClick={() => setIsConfirming(true)}
      >
        {action.label}
      </button>
      <ConfirmDialog
        isOpen={isConfirming}
        title={action.title}
        message={action.message}
        confirmLabel={action.label}
        isDangerous={action.dangerous}
        isLoading={isPending}
        onCancel={() => setIsConfirming(false)}
        onConfirm={() => void confirmAction()}
      />
    </>
  )
}
