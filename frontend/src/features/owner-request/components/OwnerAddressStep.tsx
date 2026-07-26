import type { FieldErrors, UseFormRegister } from 'react-hook-form'

import { FormField } from '../../../components/ui'
import type { CreateOwnerRequestFormValues } from '../ownerRequestSchemas'

interface OwnerAddressStepProps {
  register: UseFormRegister<CreateOwnerRequestFormValues>
  errors: FieldErrors<CreateOwnerRequestFormValues>
  addressPreview: string
  googleMapsUrl: string
}

function isValidGoogleMapsUrl(value: string) {
  try {
    const url = new URL(value)
    return url.protocol === 'https:'
      && ['maps.app.goo.gl', 'maps.google.com', 'www.google.com'].includes(url.hostname.toLowerCase())
  } catch {
    return false
  }
}

export function OwnerAddressStep({
  register,
  errors,
  addressPreview,
  googleMapsUrl,
}: OwnerAddressStepProps) {
  return (
    <section className="owner-registration-step" aria-labelledby="owner-address-step">
      <div className="owner-registration-step__heading">
        <span className="owner-registration-step__number" aria-hidden="true">2</span>
        <div>
          <h2 id="owner-address-step">Địa chỉ và vị trí</h2>
          <p>Nhập địa chỉ rõ ràng để quản trị viên có thể xác minh cơ sở.</p>
        </div>
      </div>

      <div className="owner-registration-grid">
        <div className="owner-registration-grid__full">
          <FormField
            label="Số nhà, tên đường, thôn hoặc xóm"
            placeholder="Ví dụ: 25 đường Lê Lợi"
            required
            error={errors.addressLine?.message}
            {...register('addressLine')}
          />
        </div>
        <FormField
          label="Phường hoặc xã"
          placeholder="Ví dụ: Phường Bến Nghé"
          required
          error={errors.ward?.message}
          {...register('ward')}
        />
        <FormField
          label="Quận hoặc huyện"
          placeholder="Ví dụ: Quận 1"
          required
          error={errors.district?.message}
          {...register('district')}
        />
        <div className="owner-registration-grid__full">
          <FormField
            label="Tỉnh hoặc thành phố"
            placeholder="Ví dụ: Thành phố Hồ Chí Minh"
            required
            error={errors.city?.message}
            {...register('city')}
          />
        </div>

        {addressPreview && (
          <div className="owner-address-preview owner-registration-grid__full">
            <span>Địa chỉ đầy đủ</span>
            <strong>{addressPreview}</strong>
          </div>
        )}

        <div className="form-field owner-registration-grid__full">
          <label htmlFor="googleMapsUrl">
            Đường dẫn Google Maps <span aria-hidden="true">*</span>
          </label>
          <div className="owner-map-input">
            <input
              id="googleMapsUrl"
              type="url"
              placeholder="https://maps.app.goo.gl/..."
              aria-invalid={Boolean(errors.googleMapsUrl)}
              {...register('googleMapsUrl')}
            />
            {isValidGoogleMapsUrl(googleMapsUrl) && (
              <a
                className="button button--secondary"
                href={googleMapsUrl}
                target="_blank"
                rel="noopener noreferrer"
              >
                Mở để kiểm tra
              </a>
            )}
          </div>
          <small>Chấp nhận liên kết từ Google Maps và maps.app.goo.gl.</small>
          {errors.googleMapsUrl && (
            <span className="form-field__error" role="alert">
              {errors.googleMapsUrl.message}
            </span>
          )}
        </div>

        <div className="form-field owner-registration-grid__full">
          <label htmlFor="locationNote">Ghi chú đường đi</label>
          <textarea
            id="locationNote"
            rows={3}
            maxLength={500}
            placeholder="Ví dụ: Đi vào hẻm cạnh trường học khoảng 100 m."
            aria-invalid={Boolean(errors.locationNote)}
            {...register('locationNote')}
          />
          <small>Không bắt buộc, tối đa 500 ký tự.</small>
          {errors.locationNote && (
            <span className="form-field__error" role="alert">
              {errors.locationNote.message}
            </span>
          )}
        </div>
      </div>
    </section>
  )
}
