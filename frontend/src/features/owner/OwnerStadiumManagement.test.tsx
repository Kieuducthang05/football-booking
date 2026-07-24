import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'

import { ApiError } from '../../api/apiError'
import {
  changeOwnerFieldStatus,
  changeOwnerStadiumStatus,
  createOwnerField,
  createOwnerStadium,
  deactivateOwnerField,
  deactivateOwnerStadium,
  getOwnerFields,
  getOwnerStadium,
  getOwnerStadiums,
  updateOwnerField,
  updateOwnerStadium,
} from './api/ownerStadiumApi'
import { FieldForm } from './components/FieldForm'
import { StadiumForm } from './components/StadiumForm'
import { StadiumStatusActionButton } from './components/StadiumStatusActionButton'
import {
  toCreateOwnerStadiumRequest,
  toUpdateOwnerStadiumRequest,
  toUpsertOwnerFieldRequest,
  type FieldFormValues,
  type StadiumFormValues,
} from './ownerStadiumSchemas'
import type { OwnerStadium } from './types/ownerStadium'

vi.mock('./api/ownerStadiumApi', () => ({
  changeOwnerFieldStatus: vi.fn(),
  changeOwnerStadiumStatus: vi.fn(),
  createOwnerField: vi.fn(),
  createOwnerStadium: vi.fn(),
  deactivateOwnerField: vi.fn(),
  deactivateOwnerStadium: vi.fn(),
  getOwnerFields: vi.fn(),
  getOwnerStadium: vi.fn(),
  getOwnerStadiums: vi.fn(),
  updateOwnerField: vi.fn(),
  updateOwnerStadium: vi.fn(),
}))

const mockedApiFunctions = [
  changeOwnerFieldStatus,
  changeOwnerStadiumStatus,
  createOwnerField,
  createOwnerStadium,
  deactivateOwnerField,
  deactivateOwnerStadium,
  getOwnerFields,
  getOwnerStadium,
  getOwnerStadiums,
  updateOwnerField,
  updateOwnerStadium,
]

const stadium: OwnerStadium = {
  id: 21,
  ownerId: 7,
  name: 'Sân bóng Trung Tâm',
  description: 'Địa điểm chính',
  address: '123 Nguyễn Huệ',
  ward: 'Bến Nghé',
  district: 'Quận 1',
  city: 'TP. Hồ Chí Minh',
  latitude: 10.776889,
  longitude: 106.700806,
  phone: '+84901234567',
  status: 'ACTIVE',
  createdAt: '2026-07-24T00:00:00Z',
  updatedAt: '2026-07-24T00:00:00Z',
}

function renderWithQueryClient(ui: React.ReactNode) {
  const queryClient = new QueryClient({
    defaultOptions: {
      queries: { retry: false },
      mutations: { retry: false },
    },
  })

  render(
    <QueryClientProvider client={queryClient}>
      {ui}
    </QueryClientProvider>,
  )
}

describe('owner stadium and field forms', () => {
  it('maps the create stadium form to the OpenAPI DTO without ownerId', async () => {
    const user = userEvent.setup()
    let payload: ReturnType<typeof toCreateOwnerStadiumRequest> | undefined
    const onSubmit = vi.fn(async (values: StadiumFormValues) => {
      payload = toCreateOwnerStadiumRequest(values)
    })

    render(
      <StadiumForm
        mode="create"
        onCancel={vi.fn()}
        onSubmit={onSubmit}
      />,
    )

    await user.type(screen.getByLabelText('Tên địa điểm *'), 'Sân Quận 1')
    await user.type(screen.getByLabelText('Số điện thoại *'), '+84901234567')
    await user.type(screen.getByLabelText('Địa chỉ *'), '123 Nguyễn Huệ')
    await user.type(screen.getByLabelText('Quận/huyện *'), 'Quận 1')
    await user.type(screen.getByLabelText('Tỉnh/thành phố *'), 'TP. Hồ Chí Minh')
    await user.type(screen.getByLabelText('Vĩ độ *'), '10.776889')
    await user.type(screen.getByLabelText('Kinh độ *'), '106.700806')
    await user.selectOptions(
      screen.getByLabelText('Trạng thái ban đầu'),
      'PENDING_APPROVAL',
    )
    await user.click(screen.getByRole('button', { name: 'Tạo địa điểm' }))

    await waitFor(() => expect(onSubmit).toHaveBeenCalledTimes(1))
    expect(payload).toMatchObject({
      name: 'Sân Quận 1',
      address: '123 Nguyễn Huệ',
      district: 'Quận 1',
      city: 'TP. Hồ Chí Minh',
      latitude: 10.776889,
      longitude: 106.700806,
      phone: '+84901234567',
      status: 'PENDING_APPROVAL',
    })
    expect(payload).not.toHaveProperty('ownerId')
  })

  it('reuses the stadium form for edit and omits status from update DTO', async () => {
    const user = userEvent.setup()
    let payload: ReturnType<typeof toUpdateOwnerStadiumRequest> | undefined
    const initialValues: StadiumFormValues = {
      name: stadium.name,
      description: stadium.description ?? '',
      address: stadium.address,
      ward: stadium.ward ?? '',
      district: stadium.district,
      city: stadium.city,
      latitude: String(stadium.latitude),
      longitude: String(stadium.longitude),
      phone: stadium.phone,
      status: 'DRAFT',
    }
    const onSubmit = vi.fn(async (values: StadiumFormValues) => {
      payload = toUpdateOwnerStadiumRequest(values)
    })

    render(
      <StadiumForm
        mode="edit"
        initialValues={initialValues}
        onCancel={vi.fn()}
        onSubmit={onSubmit}
      />,
    )

    expect(screen.queryByLabelText('Trạng thái ban đầu')).not.toBeInTheDocument()
    const nameInput = screen.getByLabelText('Tên địa điểm *')
    await user.clear(nameInput)
    await user.type(nameInput, 'Sân Quận 1 cập nhật')
    await user.click(screen.getByRole('button', { name: 'Lưu thay đổi' }))

    await waitFor(() => expect(onSubmit).toHaveBeenCalledTimes(1))
    expect(payload?.name).toBe('Sân Quận 1 cập nhật')
    expect(payload).not.toHaveProperty('status')
    expect(payload).not.toHaveProperty('ownerId')
  })

  it('maps the field form without stadiumId and shows duplicate-name error', async () => {
    const user = userEvent.setup()
    let payload: ReturnType<typeof toUpsertOwnerFieldRequest> | undefined
    const successSubmit = vi.fn(async (values: FieldFormValues) => {
      payload = toUpsertOwnerFieldRequest(values)
    })
    const { unmount } = render(
      <FieldForm
        mode="create"
        onCancel={vi.fn()}
        onSubmit={successSubmit}
      />,
    )

    await user.type(screen.getByLabelText('Tên sân *'), 'Sân 7A')
    await user.selectOptions(screen.getByLabelText('Loại sân *'), 'SEVEN_A_SIDE')
    await user.type(screen.getByLabelText('Sức chứa'), '14')
    await user.click(screen.getByRole('button', { name: 'Tạo sân' }))

    await waitFor(() => expect(successSubmit).toHaveBeenCalledTimes(1))
    expect(payload).toMatchObject({
      name: 'Sân 7A',
      fieldType: 'SEVEN_A_SIDE',
      capacity: 14,
    })
    expect(payload).not.toHaveProperty('stadiumId')
    expect(payload).not.toHaveProperty('ownerId')
    unmount()

    const duplicateSubmit = vi.fn().mockRejectedValue(new ApiError(
      'A field with this name already exists in the stadium',
      { status: 409, code: 'FIELD_NAME_ALREADY_EXISTS' },
    ))
    render(
      <FieldForm
        mode="edit"
        initialValues={{
          name: 'Sân 7A',
          fieldType: 'SEVEN_A_SIDE',
          surfaceType: '',
          capacity: '14',
          description: '',
        }}
        onCancel={vi.fn()}
        onSubmit={duplicateSubmit}
      />,
    )

    await user.click(screen.getByRole('button', { name: 'Lưu thay đổi' }))
    expect(await screen.findByText(
      'Tên sân đã tồn tại trong địa điểm này.',
    )).toBeInTheDocument()
  })
})

describe('owner disable confirmation', () => {
  it('does not call the soft-delete endpoint until the owner confirms', async () => {
    const user = userEvent.setup()
    for (const apiFunction of mockedApiFunctions) {
      vi.mocked(apiFunction).mockReset()
    }
    vi.mocked(deactivateOwnerStadium).mockResolvedValue(undefined)

    renderWithQueryClient(
      <StadiumStatusActionButton stadium={stadium} onError={vi.fn()} />,
    )

    await user.click(screen.getByRole('button', { name: 'Vô hiệu hóa' }))
    expect(deactivateOwnerStadium).not.toHaveBeenCalled()

    const dialog = screen.getByRole('dialog', { name: 'Vô hiệu hóa địa điểm?' })
    expect(within(dialog).getByText(/Dữ liệu không bị xóa/)).toBeInTheDocument()
    await user.click(within(dialog).getByRole('button', { name: 'Vô hiệu hóa' }))

    await waitFor(() => {
      expect(deactivateOwnerStadium).toHaveBeenCalledWith(stadium.id)
    })
  })
})
