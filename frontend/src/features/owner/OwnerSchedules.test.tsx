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

import {
  getOwnerOperatingHours,
  replaceOwnerOperatingHours,
} from './api/ownerOperatingHoursApi'
import {
  copySlotPlan,
  createSlotPlan,
  getSlotPlan,
  getSlotOverrides,
  getSlotPlans,
  previewSlotPlan,
  publishSlotPlan,
  updateSlotPlan,
} from './api/ownerSlotPlanApi'
import {
  getOwnerFields,
  getOwnerStadiums,
} from './api/ownerStadiumApi'
import { OperatingHoursForm } from './components/OperatingHoursForm'
import {
  toOperatingHoursRequest,
  toOperatingHoursFormRows,
  validateOperatingHours,
} from './ownerOperatingHoursValidation'
import { OwnerSchedulesPage } from './pages/OwnerSchedulesPage'
import type {
  OwnerField,
  OwnerStadium,
} from './types/ownerStadium'

vi.mock('./api/ownerOperatingHoursApi', () => ({
  getOwnerOperatingHours: vi.fn(),
  replaceOwnerOperatingHours: vi.fn(),
}))

vi.mock('./api/ownerSlotPlanApi', () => ({
  copySlotPlan: vi.fn(),
  createSlotOverride: vi.fn(),
  createSlotPlan: vi.fn(),
  createSlotPlanVersion: vi.fn(),
  deactivateSlotPlan: vi.fn(),
  deleteSlotOverride: vi.fn(),
  deleteSlotPlan: vi.fn(),
  getSlotOverrides: vi.fn(),
  getSlotPlan: vi.fn(),
  getSlotPlans: vi.fn(),
  previewSlotPlan: vi.fn(),
  publishSlotPlan: vi.fn(),
  updateSlotPlan: vi.fn(),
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

describe('owner schedules page data boundaries', () => {
  beforeEach(() => {
    vi.mocked(getOwnerStadiums).mockReset().mockResolvedValue([stadium])
    vi.mocked(getOwnerFields).mockReset().mockResolvedValue(fields)
    vi.mocked(getOwnerOperatingHours).mockReset().mockResolvedValue([])
    vi.mocked(replaceOwnerOperatingHours).mockReset().mockResolvedValue([])
    vi.mocked(getSlotPlans).mockReset().mockResolvedValue([])
    vi.mocked(getSlotPlan).mockReset()
    vi.mocked(copySlotPlan).mockReset()
    vi.mocked(updateSlotPlan).mockReset()
    vi.mocked(getSlotOverrides).mockReset().mockResolvedValue([])
    vi.mocked(previewSlotPlan).mockReset().mockResolvedValue({
      slots: [
        {
          startTime: '06:00:00',
          endTime: '07:00:00',
          durationMinutes: 60,
          priceAmount: 150_000,
          bookable: true,
          displayOrder: 0,
        },
      ],
      remainingMinutes: 0,
      warnings: [],
    })
    vi.mocked(createSlotPlan).mockReset().mockImplementation(
      async (fieldId, payload) => ({
        id: 99,
        fieldId,
        sourcePlanId: null,
        ...payload,
        effectiveTo: payload.effectiveTo ?? null,
        status: 'DRAFT',
        slotCount: payload.slots.length,
        minPrice: 150_000,
        maxPrice: 150_000,
        slots: payload.slots.map((slot, index) => ({
          ...slot,
          id: 500 + index,
          endTime: '07:00:00',
          durationMinutes: payload.durationMinutes,
          version: 0,
        })),
        createdAt: '2026-07-30T00:00:00Z',
        updatedAt: '2026-07-30T00:00:00Z',
        version: 0,
      }),
    )
    vi.mocked(publishSlotPlan).mockReset().mockImplementation(
      async (fieldId, planId) => ({
        id: planId,
        fieldId,
        sourcePlanId: null,
        name: 'Lịch ca tiêu chuẩn',
        durationMinutes: 60,
        breakMinutes: 0,
        windowStartTime: '06:00:00',
        windowEndTime: '22:00:00',
        effectiveFrom: '2026-07-30',
        effectiveTo: null,
        status: 'PUBLISHED',
        days: ['MONDAY'],
        slotCount: 1,
        minPrice: 150_000,
        maxPrice: 150_000,
        slots: [],
        createdAt: '2026-07-30T00:00:00Z',
        updatedAt: '2026-07-30T00:00:00Z',
        version: 1,
      }),
    )
  })

  it('loads plans by selected field and creates a published plan from the wizard', async () => {
    const user = userEvent.setup()
    renderWithQueryClient(<OwnerSchedulesPage />)

    await waitFor(() => {
      expect(getOwnerOperatingHours).toHaveBeenCalledWith(stadium.id)
      expect(getSlotPlans).toHaveBeenCalledWith(fields[0].id)
      expect(getSlotOverrides).toHaveBeenCalledWith(
        fields[0].id,
        expect.any(String),
        expect.any(String),
      )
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
      expect(getSlotPlans).toHaveBeenCalledWith(fields[1].id)
    })

    await user.click(screen.getAllByRole('button', { name: 'Tạo lịch ca' })[0])
    const dialog = screen.getByRole('dialog', { name: 'Tạo plan ca cố định' })
    await user.click(within(dialog).getByRole('button', { name: 'Tiếp tục' }))
    await user.click(within(dialog).getByRole('button', { name: 'Tiếp tục' }))
    await user.click(within(dialog).getByRole('button', {
      name: 'Sinh lại và xem trước',
    }))
    await waitFor(() => expect(previewSlotPlan).toHaveBeenCalledWith(
      fields[1].id,
      expect.objectContaining({ durationMinutes: 60, defaultPrice: 150_000 }),
    ))
    await user.click(within(dialog).getByRole('button', { name: 'Tiếp tục' }))
    await user.click(within(dialog).getByRole('button', { name: 'Tiếp tục' }))
    await user.click(within(dialog).getByRole('button', { name: 'Lưu và publish' }))

    await waitFor(() => {
      expect(createSlotPlan).toHaveBeenCalledWith(
        fields[1].id,
        expect.objectContaining({
          durationMinutes: 60,
          slots: [expect.objectContaining({ priceAmount: 150_000 })],
        }),
      )
      expect(publishSlotPlan).toHaveBeenCalledWith(fields[1].id, 99)
    })
  })

  it('loads and updates an existing draft without losing slot edits', async () => {
    const detail = {
      id: 77,
      fieldId: fields[0].id,
      sourcePlanId: null,
      name: 'Lịch ca đang sửa',
      durationMinutes: 90,
      breakMinutes: 15,
      windowStartTime: '06:00:00',
      windowEndTime: '12:00:00',
      effectiveFrom: '2030-01-01',
      effectiveTo: null,
      status: 'DRAFT' as const,
      days: ['MONDAY' as const],
      slotCount: 1,
      minPrice: 300_000,
      maxPrice: 300_000,
      slots: [{
        id: 501,
        startTime: '06:00:00',
        endTime: '07:30:00',
        durationMinutes: 90,
        priceAmount: 300_000,
        bookable: true,
        displayOrder: 0,
        version: 0,
      }],
      createdAt: '2026-07-30T00:00:00Z',
      updatedAt: '2026-07-30T00:00:00Z',
      version: 4,
    }
    vi.mocked(getSlotPlans).mockResolvedValue([detail])
    vi.mocked(getSlotPlan).mockResolvedValue(detail)
    vi.mocked(updateSlotPlan).mockResolvedValue({ ...detail, version: 5 })
    const user = userEvent.setup()
    renderWithQueryClient(<OwnerSchedulesPage />)

    await user.click(await screen.findByRole('button', { name: 'Sửa' }))
    const dialog = await screen.findByRole('dialog', {
      name: 'Chỉnh sửa plan ca',
    })
    for (let index = 0; index < 4; index += 1) {
      await user.click(within(dialog).getByRole('button', { name: 'Tiếp tục' }))
    }
    await user.click(within(dialog).getByRole('button', { name: 'Lưu bản nháp' }))

    await waitFor(() => expect(vi.mocked(updateSlotPlan).mock.calls[0]?.[2]).toEqual(
      expect.objectContaining({
        name: 'Lịch ca đang sửa',
        durationMinutes: 90,
        version: 4,
        slots: [expect.objectContaining({
          startTime: '06:00:00',
          priceAmount: 300_000,
        })],
      }),
    ))
  })
})
