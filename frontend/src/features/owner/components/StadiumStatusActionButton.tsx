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

function getStadiumAction(stadium: OwnerStadium): StadiumAction {
  switch (stadium.status) {
    case 'DRAFT':
      return {
        type: 'status',
        status: 'PENDING_APPROVAL',
        label: 'Gửi duyệt',
        title: 'Gửi địa điểm để duyệt?',
        message: `“${stadium.name}” sẽ chuyển sang trạng thái chờ quản trị viên duyệt.`,
      }
    case 'PENDING_APPROVAL':
      return {
        type: 'status',
        status: 'DRAFT',
        label: 'Thu hồi',
        title: 'Thu hồi yêu cầu duyệt?',
        message: `“${stadium.name}” sẽ được chuyển về bản nháp.`,
      }
    case 'ACTIVE':
      return {
        type: 'deactivate',
        label: 'Vô hiệu hóa',
        title: 'Vô hiệu hóa địa điểm?',
        message: `“${stadium.name}” sẽ ngừng hoạt động. Dữ liệu không bị xóa và bạn có thể gửi duyệt lại sau.`,
        dangerous: true,
      }
    case 'INACTIVE':
      return {
        type: 'status',
        status: 'PENDING_APPROVAL',
        label: 'Gửi duyệt lại',
        title: 'Gửi lại địa điểm để duyệt?',
        message: `“${stadium.name}” sẽ chuyển sang trạng thái chờ duyệt.`,
      }
    case 'REJECTED':
      return {
        type: 'status',
        status: 'DRAFT',
        label: 'Chuyển về nháp',
        title: 'Chuyển địa điểm về bản nháp?',
        message: `Bạn có thể chỉnh sửa “${stadium.name}” trước khi gửi duyệt lại.`,
      }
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
