import { getGoogleMapsUrl } from '../stadiumApplicationUrls'
import { evidenceCategoryLabels } from './stadiumEvidenceLabels'
import type { CreateStadiumApplicationFormValues } from '../stadiumApplicationSchemas'
import type { StadiumApplicationEvidence } from '../types/stadiumApplicationTypes'

interface StadiumApplicationReviewStepProps {
  values: CreateStadiumApplicationFormValues
  evidences: StadiumApplicationEvidence[]
  confirmed: boolean
  onConfirmed: (value: boolean) => void
  onEditStep: (step: number) => void
}

export function StadiumApplicationReviewStep({
  values,
  evidences,
  confirmed,
  onConfirmed,
  onEditStep,
}: StadiumApplicationReviewStepProps) {
  const mapUrl = getGoogleMapsUrl(values.googleMapsUrl)
  const fullAddress = [values.addressLine, values.ward, values.city]
    .filter(Boolean)
    .join(', ')

  return (
    <section className="owner-registration-step" aria-labelledby="owner-review-step">
      <div className="owner-registration-step__heading">
        <span className="owner-registration-step__number" aria-hidden="true">4</span>
        <div>
          <h2 id="owner-review-step">Kiểm tra và gửi hồ sơ</h2>
          <p>Hãy kiểm tra kỹ thông tin trước khi gửi yêu cầu xét duyệt.</p>
        </div>
      </div>

      <div className="owner-review-section">
        <div className="owner-review-section__heading">
          <h3>Thông tin cơ sở</h3>
          <button type="button" onClick={() => onEditStep(1)}>Chỉnh sửa</button>
        </div>
        <dl className="owner-review-grid">
          <div><dt>Tên cơ sở</dt><dd>{values.businessName}</dd></div>
          <div><dt>Người đại diện</dt><dd>{values.representativeName}</dd></div>
          <div><dt>Số điện thoại</dt><dd>{values.contactPhone}</dd></div>
          <div><dt>Email</dt><dd>{values.contactEmail}</dd></div>
          {values.businessDescription && (
            <div className="owner-review-grid__full">
              <dt>Mô tả</dt><dd>{values.businessDescription}</dd>
            </div>
          )}
        </dl>
      </div>

      <div className="owner-review-section">
        <div className="owner-review-section__heading">
          <h3>Địa chỉ và vị trí</h3>
          <button type="button" onClick={() => onEditStep(2)}>Chỉnh sửa</button>
        </div>
        <dl className="owner-review-grid">
          <div className="owner-review-grid__full"><dt>Địa chỉ</dt><dd>{fullAddress}</dd></div>
          {values.locationNote && (
            <div className="owner-review-grid__full"><dt>Ghi chú đường đi</dt><dd>{values.locationNote}</dd></div>
          )}
        </dl>
        {mapUrl && (
          <a href={mapUrl} target="_blank" rel="noopener noreferrer">
            Mở vị trí trên Google Maps
          </a>
        )}
      </div>

      <div className="owner-review-section">
        <div className="owner-review-section__heading">
          <h3>Minh chứng ({evidences.length})</h3>
          <button type="button" onClick={() => onEditStep(3)}>Chỉnh sửa</button>
        </div>
        <ul className="owner-review-evidences">
          {evidences.map((item, index) => (
            <li key={`${item.id ?? item.externalUrl}-${index}`}>
              <strong>{item.title || item.originalFileName || `Minh chứng ${index + 1}`}</strong>
              <span>{evidenceCategoryLabels[item.category]} · {item.sourceType === 'FILE' ? 'Tệp tải lên' : 'Đường dẫn'}</span>
            </li>
          ))}
        </ul>
      </div>

      <label className="owner-confirmation">
        <input
          type="checkbox"
          checked={confirmed}
          onChange={(event) => onConfirmed(event.target.checked)}
        />
        <span>
          <strong>Tôi xác nhận thông tin trên là chính xác.</strong>
          <small>Tôi chịu trách nhiệm về tính hợp lệ của thông tin và tài liệu đã cung cấp.</small>
        </span>
      </label>
    </section>
  )
}
