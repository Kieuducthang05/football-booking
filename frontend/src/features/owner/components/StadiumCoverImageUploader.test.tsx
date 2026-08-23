import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { StadiumCoverImageUploader } from './StadiumCoverImageUploader'
import {
  useRemoveOwnerStadiumCoverImage,
  useReplaceOwnerStadiumCoverImage,
} from '../hooks/useOwnerStadiums'
import type { OwnerStadium } from '../types/ownerStadium'

vi.mock('../hooks/useOwnerStadiums', () => ({
  useRemoveOwnerStadiumCoverImage: vi.fn(),
  useReplaceOwnerStadiumCoverImage: vi.fn(),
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

describe('StadiumCoverImageUploader', () => {
  const replace = vi.fn()
  const remove = vi.fn()

  beforeEach(() => {
    replace.mockReset().mockResolvedValue(stadium)
    remove.mockReset().mockResolvedValue(undefined)
    vi.mocked(useReplaceOwnerStadiumCoverImage).mockReturnValue({
      isPending: false,
      mutateAsync: replace,
    } as unknown as ReturnType<typeof useReplaceOwnerStadiumCoverImage>)
    vi.mocked(useRemoveOwnerStadiumCoverImage).mockReturnValue({
      isPending: false,
      mutateAsync: remove,
    } as unknown as ReturnType<typeof useRemoveOwnerStadiumCoverImage>)
    Object.defineProperty(URL, 'createObjectURL', {
      configurable: true,
      value: vi.fn(() => 'blob:cover-preview'),
    })
    Object.defineProperty(URL, 'revokeObjectURL', {
      configurable: true,
      value: vi.fn(),
    })
  })

  it('uploads a valid image selected by the owner', async () => {
    const user = userEvent.setup({ applyAccept: false })
    render(<StadiumCoverImageUploader stadium={stadium} />)

    const file = new File(
      [new Uint8Array([0x89, 0x50, 0x4e, 0x47])],
      'stadium.png',
      { type: 'image/png' },
    )
    await user.upload(screen.getByLabelText('Chọn ảnh đại diện sân'), file)

    await waitFor(() => expect(replace).toHaveBeenCalledWith(file))
  })

  it('rejects unsupported image formats before calling the API', async () => {
    const user = userEvent.setup({ applyAccept: false })
    render(<StadiumCoverImageUploader stadium={stadium} />)

    const file = new File(['image'], 'stadium.gif', { type: 'image/gif' })
    await user.upload(screen.getByLabelText('Chọn ảnh đại diện sân'), file)

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Chỉ chấp nhận ảnh JPEG, PNG hoặc WEBP.',
    )
    expect(replace).not.toHaveBeenCalled()
  })
})
