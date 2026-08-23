import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import {
  useRemoveOwnerStadiumDiagram,
  useReplaceOwnerStadiumDiagram,
} from '../hooks/useOwnerStadiums'
import type { OwnerStadium } from '../types/ownerStadium'
import { StadiumDiagramUploader } from './StadiumDiagramUploader'

vi.mock('../hooks/useOwnerStadiums', () => ({
  useRemoveOwnerStadiumDiagram: vi.fn(),
  useReplaceOwnerStadiumDiagram: vi.fn(),
}))

const stadium: OwnerStadium = {
  id: 21,
  ownerId: 7,
  name: 'Sân Trung Tâm',
  address: '123 Nguyễn Huệ',
  city: 'TP. Hồ Chí Minh',
  phone: '+84901234567',
  status: 'ACTIVE',
  createdAt: '2026-08-21T00:00:00Z',
  updatedAt: '2026-08-21T00:00:00Z',
}

describe('StadiumDiagramUploader', () => {
  const replace = vi.fn()
  const remove = vi.fn()

  beforeEach(() => {
    replace.mockReset().mockResolvedValue(stadium)
    remove.mockReset().mockResolvedValue(undefined)
    vi.mocked(useReplaceOwnerStadiumDiagram).mockReturnValue({
      isPending: false,
      mutateAsync: replace,
    } as unknown as ReturnType<typeof useReplaceOwnerStadiumDiagram>)
    vi.mocked(useRemoveOwnerStadiumDiagram).mockReturnValue({
      isPending: false,
      mutateAsync: remove,
    } as unknown as ReturnType<typeof useRemoveOwnerStadiumDiagram>)
    Object.defineProperty(URL, 'createObjectURL', {
      configurable: true,
      value: vi.fn(() => 'blob:diagram-preview'),
    })
    Object.defineProperty(URL, 'revokeObjectURL', {
      configurable: true,
      value: vi.fn(),
    })
  })

  it('uploads a valid stadium diagram', async () => {
    const user = userEvent.setup({ applyAccept: false })
    render(<StadiumDiagramUploader stadium={stadium} />)
    const file = new File(
      [new Uint8Array([0x89, 0x50, 0x4e, 0x47])],
      'diagram.png',
      { type: 'image/png' },
    )

    await user.upload(screen.getByLabelText('Chọn sơ đồ sân đấu'), file)

    await waitFor(() => expect(replace).toHaveBeenCalledWith(file))
  })

  it('rejects unsupported diagram formats before calling the API', async () => {
    const user = userEvent.setup({ applyAccept: false })
    render(<StadiumDiagramUploader stadium={stadium} />)
    const file = new File(['diagram'], 'diagram.svg', { type: 'image/svg+xml' })

    await user.upload(screen.getByLabelText('Chọn sơ đồ sân đấu'), file)

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Chỉ chấp nhận sơ đồ dạng JPEG, PNG hoặc WEBP.',
    )
    expect(replace).not.toHaveBeenCalled()
  })
})
