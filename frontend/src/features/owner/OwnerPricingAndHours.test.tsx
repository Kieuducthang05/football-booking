import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import {
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../../api/apiError'
import {
  createFieldPrice,
  deleteFieldPrice,
  getFieldPrices,
  getOwnerOperatingHours,
  replaceOwnerOperatingHours,
  updateFieldPrice,
} from './api/ownerPricingApi'
import {
  getOwnerFields,
  getOwnerStadiums,
} from './api/ownerStadiumApi'
import { OperatingHoursForm } from './components/OperatingHoursForm'
import { PriceRuleForm } from './components/PriceRuleForm'
import {
  toOperatingHoursRequest,
  toOperatingHoursFormRows,
  validateOperatingHours,
  validatePriceRule,
} from './ownerPricingValidation'
import { OwnerPricingAndHoursPage } from './pages/OwnerPricingAndHoursPage'
import type { FieldPriceRule } from './types/ownerPricing'
import type {
  OwnerField,
  OwnerStadium,
} from './types/ownerStadium'

vi.mock('./api/ownerPricingApi', () => ({
  createFieldPrice: vi.fn(),
  deleteFieldPrice: vi.fn(),
  getFieldPrices: vi.fn(),
  getOwnerOperatingHours: vi.fn(),
  replaceOwnerOperatingHours: vi.fn(),
  updateFieldPrice: vi.fn(),
}))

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

const stadium: OwnerStadium = {
  id: 21,
  ownerId: 7,
  name: 'Cụm sân Trung Tâm',
  description: null,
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

const fields: OwnerField[] = [
  {
    id: 31,
    stadiumId: stadium.id,
    name: 'Sân 5A',
    fieldType: 'FIVE_A_SIDE',
    surfaceType: 'Cỏ nhân tạo',
    capacity: 10,
    description: null,
    status: 'ACTIVE',
    createdAt: '2026-07-24T00:00:00Z',
    updatedAt: '2026-07-24T00:00:00Z',
  },
  {
    id: 32,
    stadiumId: stadium.id,
    name: 'Sân 7B',
    fieldType: 'SEVEN_A_SIDE',
    surfaceType: 'Cỏ nhân tạo',
    capacity: 14,
    description: null,
    status: 'ACTIVE',
    createdAt: '2026-07-24T00:00:00Z',
    updatedAt: '2026-07-24T00:00:00Z',
  },
]

function priceRule(fieldId: number, id: number, price: number): FieldPriceRule {
  return {
    id,
    fieldId,
    dayOfWeek: 'MONDAY',
    startTime: '06:00:00',
    endTime: '10:00:00',
    pricePerHour: price,
    effectiveFrom: '2026-01-01',
    effectiveTo: null,
    status: 'ACTIVE',
    createdAt: '2026-07-24T00:00:00Z',
    updatedAt: '2026-07-24T00:00:00Z',
  }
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

describe('operating hours validation', () => {
  it('always presents seven days and does not send times for closed days', () => {
    const rows = toOperatingHoursFormRows([])

    expect(rows).toHaveLength(7)
    const request = toOperatingHoursRequest(rows)
    expect(request.hours).toHaveLength(7)
    expect(request.hours[0]).toEqual({
      dayOfWeek: 'MONDAY',
      closed: true,
    })
    expect(request.hours[0]).not.toHaveProperty('openTime')
    expect(request.hours[0]).not.toHaveProperty('closeTime')
  })

  it('blocks an open day whose opening time is not before closing time', async () => {
    const user = userEvent.setup()
    const onSave = vi.fn().mockResolvedValue(undefined)

    render(<OperatingHoursForm hours={[]} isSaving={false} onSave={onSave} />)

    expect(screen.getAllByRole('checkbox')).toHaveLength(7)
    await user.click(screen.getAllByRole('checkbox')[0])
    fireEvent.change(screen.getByLabelText('Giờ mở cửa Thứ Hai'), {
      target: { value: '22:00' },
    })
    fireEvent.change(screen.getByLabelText('Giờ đóng cửa Thứ Hai'), {
      target: { value: '06:00' },
    })
    await user.click(screen.getByRole('button', {
      name: 'Lưu giờ hoạt động',
    }))

    expect(await screen.findByText(
      'Giờ mở cửa phải trước giờ đóng cửa.',
    )).toBeInTheDocument()
    expect(onSave).not.toHaveBeenCalled()
    expect(validateOperatingHours([
      {
        dayOfWeek: 'MONDAY',
        openTime: '22:00',
        closeTime: '06:00',
        closed: false,
      },
    ])).toHaveProperty('MONDAY')
  })
})

describe('field price validation and backend overlap', () => {
  it('validates only basic time, price, and effective date errors locally', () => {
    const errors = validatePriceRule({
      dayOfWeek: 'MONDAY',
      startTime: '18:00',
      endTime: '17:00',
      pricePerHour: '-1',
      effectiveFrom: '2026-08-02',
      effectiveTo: '2026-08-01',
      status: 'ACTIVE',
    })

    expect(errors.endTime).toBe('Giờ bắt đầu phải trước giờ kết thúc.')
    expect(errors.pricePerHour).toBe('Giá theo giờ phải lớn hơn hoặc bằng 0.')
    expect(errors.effectiveTo).toBe(
      'Ngày kết thúc không được trước ngày bắt đầu.',
    )
  })

  it('shows overlap only from the FIELD_PRICE_OVERLAP backend response', async () => {
    const user = userEvent.setup()
    const onSubmit = vi.fn().mockRejectedValue(new ApiError(
      'An active price rule overlaps',
      { status: 409, code: 'FIELD_PRICE_OVERLAP' },
    ))

    render(<PriceRuleForm onSubmit={onSubmit} onCancel={vi.fn()} />)

    fireEvent.change(screen.getByLabelText('Giờ bắt đầu *'), {
      target: { value: '18:00' },
    })
    fireEvent.change(screen.getByLabelText('Giờ kết thúc *'), {
      target: { value: '22:00' },
    })
    await user.type(screen.getByLabelText('Giá mỗi giờ (VND) *'), '150000')
    fireEvent.change(screen.getByLabelText('Áp dụng từ ngày *'), {
      target: { value: '2026-08-01' },
    })
    await user.click(screen.getByRole('button', { name: 'Tạo bảng giá' }))

    await waitFor(() => expect(onSubmit).toHaveBeenCalledTimes(1))
    expect(await screen.findByText('Bảng giá bị trùng')).toBeInTheDocument()
  })
})

describe('pricing and hours page data boundaries', () => {
  beforeEach(() => {
    vi.mocked(getOwnerStadiums).mockReset().mockResolvedValue([stadium])
    vi.mocked(getOwnerFields).mockReset().mockResolvedValue(fields)
    vi.mocked(getOwnerOperatingHours).mockReset().mockResolvedValue([])
    vi.mocked(replaceOwnerOperatingHours).mockReset().mockResolvedValue([])
    vi.mocked(getFieldPrices).mockReset().mockImplementation(async (fieldId) => [
      priceRule(fieldId, fieldId + 100, fieldId === 31 ? 100_000 : 200_000),
    ])
    vi.mocked(createFieldPrice).mockReset().mockImplementation(
      async (fieldId, payload) => ({
        ...priceRule(fieldId, 999, payload.pricePerHour),
        ...payload,
        effectiveTo: payload.effectiveTo ?? null,
      }),
    )
    vi.mocked(updateFieldPrice).mockReset()
    vi.mocked(deleteFieldPrice).mockReset()
  })

  it('loads rules by selected field and refetches after saves', async () => {
    const user = userEvent.setup()
    renderWithQueryClient(<OwnerPricingAndHoursPage />)

    await waitFor(() => {
      expect(getOwnerOperatingHours).toHaveBeenCalledWith(stadium.id)
      expect(getFieldPrices).toHaveBeenCalledWith(fields[0].id)
    })

    await user.click(screen.getByRole('button', {
      name: 'Lưu giờ hoạt động',
    }))
    await waitFor(() => {
      expect(replaceOwnerOperatingHours).toHaveBeenCalledTimes(1)
      expect(vi.mocked(getOwnerOperatingHours).mock.calls.length).toBeGreaterThan(1)
    })

    await user.selectOptions(screen.getByLabelText('Sân'), String(fields[1].id))
    await waitFor(() => {
      expect(getFieldPrices).toHaveBeenCalledWith(fields[1].id)
    })

    await user.click(screen.getByRole('button', { name: 'Tạo bảng giá' }))
    fireEvent.change(screen.getByLabelText('Giờ bắt đầu *'), {
      target: { value: '10:00' },
    })
    fireEvent.change(screen.getByLabelText('Giờ kết thúc *'), {
      target: { value: '12:00' },
    })
    await user.type(screen.getByLabelText('Giá mỗi giờ (VND) *'), '250000')
    fireEvent.change(screen.getByLabelText('Áp dụng từ ngày *'), {
      target: { value: '2026-08-01' },
    })
    await user.click(within(
      screen.getByRole('dialog', { name: 'Tạo bảng giá' }),
    ).getByRole('button', { name: 'Tạo bảng giá' }))

    await waitFor(() => {
      expect(createFieldPrice).toHaveBeenCalledWith(
        fields[1].id,
        expect.objectContaining({ pricePerHour: 250_000 }),
      )
      expect(
        vi.mocked(getFieldPrices).mock.calls.filter(
          ([requestedFieldId]) => requestedFieldId === fields[1].id,
        ).length,
      ).toBeGreaterThan(1)
    })
  })
})
