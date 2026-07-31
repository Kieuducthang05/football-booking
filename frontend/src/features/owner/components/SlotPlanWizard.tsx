import { useEffect, useMemo, useState } from 'react'

import { ErrorMessage, LoadingSpinner } from '../../../components/ui'
import { ApiError } from '../../../api/apiError'
import {
  useCreateSlotPlan,
  usePreviewSlotPlan,
  usePublishSlotPlan,
  useUpdateSlotPlan,
} from '../hooks/useOwnerSlotPlans'
import { addMinutes, validateSlotPlan } from '../ownerSlotPlanValidation'
import { weekDayLabels } from '../ownerOperatingHoursValidation'
import { weekDays, type WeekDay } from '../types/ownerOperatingHours'
import type {
  CreateSlotPlanRequest,
  SlotPlanDetail,
  SlotTemplateInput,
} from '../types/ownerSlotPlan'

const steps = ['Thông tin', 'Ngày áp dụng', 'Sinh ca', 'Giá từng ca', 'Xác nhận']

function today() {
  return new Date().toISOString().slice(0, 10)
}

interface SlotPlanWizardProps {
  fieldId: number
  fieldName?: string
  initialPlan?: SlotPlanDetail
  onCancel: () => void
  onSaved: () => void
}

export function SlotPlanWizard({
  fieldId,
  fieldName,
  initialPlan,
  onCancel,
  onSaved,
}: SlotPlanWizardProps) {
  const [step, setStep] = useState(0)
  const [name, setName] = useState(initialPlan?.name ?? 'Lịch ca tiêu chuẩn')
  const [durationMinutes, setDurationMinutes] = useState(
    initialPlan?.durationMinutes ?? 60,
  )
  const [breakMinutes, setBreakMinutes] = useState(initialPlan?.breakMinutes ?? 0)
  const [windowStartTime, setWindowStartTime] = useState(
    initialPlan?.windowStartTime.slice(0, 5) ?? '06:00',
  )
  const [windowEndTime, setWindowEndTime] = useState(
    initialPlan?.windowEndTime.slice(0, 5) ?? '22:00',
  )
  const [effectiveFrom, setEffectiveFrom] = useState(
    initialPlan?.effectiveFrom ?? today(),
  )
  const [effectiveTo, setEffectiveTo] = useState(initialPlan?.effectiveTo ?? '')
  const [days, setDays] = useState<WeekDay[]>(
    initialPlan?.days ?? [...weekDays],
  )
  const initialPrice = initialPlan?.slots[0]?.priceAmount ?? 150_000
  const [defaultPrice, setDefaultPrice] = useState(initialPrice)
  const [bulkPrice, setBulkPrice] = useState(initialPrice)
  const [slots, setSlots] = useState<SlotTemplateInput[]>(
    initialPlan?.slots.map((slot) => ({
      startTime: slot.startTime,
      priceAmount: slot.priceAmount,
      bookable: slot.bookable,
      displayOrder: slot.displayOrder,
    })) ?? [],
  )
  const [selectedSlotIndexes, setSelectedSlotIndexes] = useState<number[]>([])
  const [errors, setErrors] = useState<string[]>([])
  const [submitError, setSubmitError] = useState<string | null>(null)
  const preview = usePreviewSlotPlan(fieldId)
  const create = useCreateSlotPlan(fieldId)
  const update = useUpdateSlotPlan(fieldId)
  const publish = usePublishSlotPlan(fieldId)
  const isSaving = create.isPending || update.isPending || publish.isPending

  useEffect(() => {
    const warnBeforeUnload = (event: BeforeUnloadEvent) => {
      event.preventDefault()
    }
    window.addEventListener('beforeunload', warnBeforeUnload)
    return () => window.removeEventListener('beforeunload', warnBeforeUnload)
  }, [])

  const payload = useMemo<CreateSlotPlanRequest>(() => ({
    name: name.trim(),
    durationMinutes,
    breakMinutes,
    windowStartTime,
    windowEndTime,
    effectiveFrom,
    ...(effectiveTo ? { effectiveTo } : {}),
    days,
    slots,
  }), [
    breakMinutes,
    days,
    durationMinutes,
    effectiveFrom,
    effectiveTo,
    name,
    slots,
    windowEndTime,
    windowStartTime,
  ])

  const generate = async () => {
    setSubmitError(null)
    try {
      const result = await preview.mutateAsync({
        windowStartTime,
        windowEndTime,
        durationMinutes,
        breakMinutes,
        defaultPrice,
      })
      setSlots(result.slots.map((slot) => ({
        startTime: slot.startTime,
        priceAmount: slot.priceAmount,
        bookable: slot.bookable,
        displayOrder: slot.displayOrder,
      })))
      setErrors(result.warnings)
    } catch (error) {
      setSubmitError(error instanceof Error ? error.message : 'Không thể sinh ca.')
    }
  }

  const next = async () => {
    setErrors([])
    if (step === 0) {
      const basicErrors = validateSlotPlan({ ...payload, days: ['MONDAY'], slots: [{
        startTime: windowStartTime,
        priceAmount: defaultPrice,
        bookable: true,
        displayOrder: 0,
      }] }).filter((error) => !error.includes('ngày') && !error.includes('ca.'))
      if (basicErrors.length > 0) {
        setErrors(basicErrors)
        return
      }
    }
    if (step === 1 && days.length === 0) {
      setErrors(['Chọn ít nhất một ngày áp dụng.'])
      return
    }
    if (step === 2 && slots.length === 0) {
      await generate()
      return
    }
    setStep((current) => Math.min(current + 1, steps.length - 1))
  }

  const save = async (shouldPublish: boolean) => {
    const validationErrors = validateSlotPlan(payload)
    if (validationErrors.length > 0) {
      setErrors(validationErrors)
      return
    }
    setSubmitError(null)
    try {
      const saved = initialPlan
        ? await update.mutateAsync({
          planId: initialPlan.id,
          payload: { ...payload, version: initialPlan.version },
        })
        : await create.mutateAsync(payload)
      if (shouldPublish) await publish.mutateAsync(saved.id)
      onSaved()
    } catch (error) {
      const conflict = error instanceof ApiError && (
        error.code === 'SLOT_PLAN_CONFLICT'
        || error.code === 'SLOT_PLAN_OUTSIDE_OPERATING_HOURS'
      )
      setSubmitError(conflict
        ? 'Plan trùng hiệu lực hoặc ca nằm ngoài giờ hoạt động. Hãy điều chỉnh trước khi publish.'
        : error instanceof Error ? error.message : 'Không thể lưu lịch ca.')
    }
  }

  return (
    <div className="slot-plan-wizard">
      <ol className="slot-plan-wizard__steps">
        {steps.map((label, index) => (
          <li
            className={index === step ? 'is-active' : index < step ? 'is-done' : ''}
            key={label}
          >
            <span>{index + 1}</span>{label}
          </li>
        ))}
      </ol>

      {errors.length > 0 && (
        <div className="slot-plan-wizard__notice" role="alert">
          {errors.map((error) => <p key={error}>{error}</p>)}
        </div>
      )}
      {submitError && (
        <ErrorMessage title="Chưa thể hoàn tất" message={submitError} />
      )}

      {step === 0 && (
        <div className="slot-plan-form-grid">
          <label>
            <span>Tên lịch ca *</span>
            <input value={name} onChange={(event) => setName(event.target.value)} />
          </label>
          <label>
            <span>Ngày bắt đầu *</span>
            <input
              type="date"
              value={effectiveFrom}
              onChange={(event) => setEffectiveFrom(event.target.value)}
            />
          </label>
          <label>
            <span>Ngày kết thúc</span>
            <input
              type="date"
              min={effectiveFrom}
              value={effectiveTo}
              onChange={(event) => setEffectiveTo(event.target.value)}
            />
          </label>
        </div>
      )}

      {step === 1 && (
        <fieldset className="slot-plan-day-picker">
          <legend>Chọn ngày áp dụng</legend>
          <div className="slot-plan-quick-actions">
            <button type="button" onClick={() => setDays([...weekDays])}>
              Cả tuần
            </button>
            <button
              type="button"
              onClick={() => setDays(weekDays.slice(0, 5) as WeekDay[])}
            >
              Thứ 2–6
            </button>
            <button
              type="button"
              onClick={() => setDays(['SATURDAY', 'SUNDAY'])}
            >
              Cuối tuần
            </button>
          </div>
          <div className="slot-plan-days">
            {weekDays.map((day) => (
              <label key={day}>
                <input
                  type="checkbox"
                  checked={days.includes(day)}
                  onChange={(event) => setDays((current) => (
                    event.target.checked
                      ? [...current, day]
                      : current.filter((value) => value !== day)
                  ))}
                />
                {weekDayLabels[day]}
              </label>
            ))}
          </div>
        </fieldset>
      )}

      {step === 2 && (
        <div className="slot-plan-generator">
          <div className="slot-plan-form-grid">
            <label>
              <span>Giờ bắt đầu *</span>
              <input
                type="time"
                value={windowStartTime}
                onChange={(event) => setWindowStartTime(event.target.value)}
              />
            </label>
            <label>
              <span>Giờ kết thúc *</span>
              <input
                type="time"
                value={windowEndTime}
                onChange={(event) => setWindowEndTime(event.target.value)}
              />
            </label>
            <label>
              <span>Thời lượng ca (phút) *</span>
              <input
                type="number"
                min="30"
                max="240"
                step="15"
                value={durationMinutes}
                onChange={(event) => setDurationMinutes(Number(event.target.value))}
              />
            </label>
            <label>
              <span>Nghỉ giữa ca (phút)</span>
              <input
                type="number"
                min="0"
                max="60"
                step="5"
                value={breakMinutes}
                onChange={(event) => setBreakMinutes(Number(event.target.value))}
              />
            </label>
            <label>
              <span>Giá mặc định (VND) *</span>
              <input
                type="number"
                min="0"
                step="1000"
                value={defaultPrice}
                onChange={(event) => setDefaultPrice(Number(event.target.value))}
              />
            </label>
          </div>
          <button
            className="button button--secondary"
            type="button"
            disabled={preview.isPending}
            onClick={() => void generate()}
          >
            {preview.isPending ? 'Đang sinh ca...' : 'Sinh lại và xem trước'}
          </button>
          {slots.length > 0 && (
            <p className="owner-save-success">
              Đã sinh {slots.length} ca. Bấm “Tiếp tục” để chỉnh giá.
            </p>
          )}
        </div>
      )}

      {step === 3 && (
        <div className="slot-price-editor">
          <div className="slot-price-editor__bulk">
            <label className="owner-closed-toggle">
              <input
                type="checkbox"
                checked={slots.length > 0
                  && selectedSlotIndexes.length === slots.length}
                onChange={(event) => setSelectedSlotIndexes(
                  event.target.checked ? slots.map((_, index) => index) : [],
                )}
              />
              Chọn tất cả
            </label>
            <label>
              <span>Giá cho ca đã chọn</span>
              <input
                type="number"
                min="0"
                step="1000"
                value={bulkPrice}
                onChange={(event) => setBulkPrice(Number(event.target.value))}
              />
            </label>
            <button
              className="button button--secondary"
              type="button"
              disabled={selectedSlotIndexes.length === 0}
              onClick={() => setSlots((current) => current.map(
                (slot, index) => selectedSlotIndexes.includes(index)
                  ? { ...slot, priceAmount: bulkPrice }
                  : slot,
              ))}
            >
              Áp dụng ({selectedSlotIndexes.length})
            </button>
          </div>
          <div className="slot-price-editor__header" aria-hidden="true">
            <span>Chọn</span>
            <span>Bắt đầu</span>
            <span>Kết thúc</span>
            <span>Phút</span>
            <span>Giá/ca</span>
            <span>Trạng thái</span>
            <span />
          </div>
          <div className="slot-price-editor__rows">
            {slots.map((slot, index) => (
              <div className="slot-price-editor__row" key={`${slot.startTime}-${index}`}>
                <input
                  aria-label={`Chọn ca ${slot.startTime.slice(0, 5)}`}
                  type="checkbox"
                  checked={selectedSlotIndexes.includes(index)}
                  onChange={(event) => setSelectedSlotIndexes((current) => (
                    event.target.checked
                      ? [...current, index]
                      : current.filter((value) => value !== index)
                  ))}
                />
                <label>
                  <span className="sr-only">
                    Giờ bắt đầu ca {index + 1}
                  </span>
                  <input
                    type="time"
                    value={slot.startTime.slice(0, 5)}
                    onChange={(event) => setSlots((current) => current.map(
                      (item, itemIndex) => itemIndex === index
                        ? { ...item, startTime: event.target.value }
                        : item,
                    ))}
                  />
                </label>
                <strong>{addMinutes(slot.startTime, durationMinutes)}</strong>
                <span>{durationMinutes}</span>
                <label>
                  <span className="sr-only">Giá ca {slot.startTime.slice(0, 5)}</span>
                  <input
                    type="number"
                    min="0"
                    step="1000"
                    value={slot.priceAmount}
                    onChange={(event) => setSlots((current) => current.map(
                      (item, itemIndex) => itemIndex === index
                        ? { ...item, priceAmount: Number(event.target.value) }
                        : item,
                    ))}
                  />
                </label>
                <label className="owner-closed-toggle">
                  <input
                    type="checkbox"
                    checked={slot.bookable}
                    onChange={(event) => setSlots((current) => current.map(
                      (item, itemIndex) => itemIndex === index
                        ? { ...item, bookable: event.target.checked }
                        : item,
                    ))}
                  />
                  Cho đặt
                </label>
                <button
                  className="button button--danger-outline"
                  type="button"
                  onClick={() => setSlots((current) => current
                    .filter((_, itemIndex) => itemIndex !== index)
                    .map((item, displayOrder) => ({ ...item, displayOrder })))}
                >
                  Xóa
                </button>
              </div>
            ))}
          </div>
        </div>
      )}

      {step === 4 && (
        <div className="slot-plan-review">
          <h3>{name}</h3>
          <dl>
            <div><dt>Sân</dt><dd>{fieldName ?? `#${fieldId}`}</dd></div>
            <div><dt>Hiệu lực</dt><dd>{effectiveFrom} – {effectiveTo || 'không giới hạn'}</dd></div>
            <div><dt>Ngày áp dụng</dt><dd>{days.map((day) => weekDayLabels[day]).join(', ')}</dd></div>
            <div><dt>Cấu hình</dt><dd>{slots.length} ca · {durationMinutes} phút/ca · nghỉ {breakMinutes} phút</dd></div>
          </dl>
          <p>
            Lưu nháp để kiểm tra thêm, hoặc publish ngay. Plan đã publish chỉ
            được thay đổi bằng một phiên bản mới để bảo toàn lịch sử booking.
          </p>
        </div>
      )}

      <div className="slot-plan-wizard__footer">
        <button
          className="button button--secondary"
          type="button"
          onClick={step === 0 ? onCancel : () => setStep((current) => current - 1)}
        >
          {step === 0 ? 'Hủy' : 'Quay lại'}
        </button>
        {step < steps.length - 1 ? (
          <button className="button" type="button" onClick={() => void next()}>
            Tiếp tục
          </button>
        ) : (
          <>
            <button
              className="button button--secondary"
              type="button"
              disabled={isSaving}
              onClick={() => void save(false)}
            >
              Lưu bản nháp
            </button>
            <button
              className="button"
              type="button"
              disabled={isSaving}
              onClick={() => void save(true)}
            >
              {isSaving ? (
                <LoadingSpinner label="Đang lưu..." size="small" />
              ) : 'Lưu và publish'}
            </button>
          </>
        )}
      </div>
    </div>
  )
}
