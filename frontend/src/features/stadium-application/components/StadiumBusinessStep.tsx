import type { FieldErrors, UseFormRegister } from 'react-hook-form'

import { FormField } from '../../../components/ui'
import type { CreateStadiumApplicationFormValues } from '../stadiumApplicationSchemas'

interface StadiumBusinessStepProps {
  register: UseFormRegister<CreateStadiumApplicationFormValues>
  errors: FieldErrors<CreateStadiumApplicationFormValues>
}

export function StadiumBusinessStep({ register, errors }: StadiumBusinessStepProps) {
  return (
    <section className="owner-registration-step" aria-labelledby="owner-business-step">
      <div className="owner-registration-step__heading">
        <span className="owner-registration-step__number" aria-hidden="true">1</span>
        <div>
          <h2 id="owner-business-step">Thông tin cơ sở</h2>
          <p>Cho chúng tôi biết thông tin liên hệ và đơn vị bạn đang vận hành.</p>
        </div>
      </div>

      <div className="owner-registration-grid">
        <FormField
          label="Tên cơ sở kinh doanh"
          placeholder="Ví dụ: Sân bóng Thống Nhất"
          description="Tên này sẽ được dùng trong quá trình xét duyệt."
          required
          error={errors.businessName?.message}
          {...register('businessName')}
        />
        <FormField
          label="Tên người đại diện"
          placeholder="Ví dụ: Nguyễn Văn An"
          required
          error={errors.representativeName?.message}
          {...register('representativeName')}
        />
        <FormField
          label="Số điện thoại liên hệ"
          type="tel"
          inputMode="tel"
          placeholder="Ví dụ: 0901 234 567"
          description="Có thể nhập số Việt Nam; hệ thống sẽ tự chuẩn hóa."
          required
          error={errors.contactPhone?.message}
          {...register('contactPhone')}
        />
        <FormField
          label="Email liên hệ"
          type="email"
          placeholder="Ví dụ: lienhe@santhethao.vn"
          required
          error={errors.contactEmail?.message}
          {...register('contactEmail')}
        />
        <div className="form-field owner-registration-grid__full">
          <label htmlFor="businessDescription">Mô tả ngắn về cơ sở</label>
          <textarea
            id="businessDescription"
            rows={4}
            maxLength={1000}
            placeholder="Quy mô sân, loại mặt sân, thời gian hoạt động..."
            aria-invalid={Boolean(errors.businessDescription)}
            {...register('businessDescription')}
          />
          <small>Không bắt buộc, tối đa 1.000 ký tự.</small>
          {errors.businessDescription && (
            <span className="form-field__error" role="alert">
              {errors.businessDescription.message}
            </span>
          )}
        </div>
      </div>
    </section>
  )
}
