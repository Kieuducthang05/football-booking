import { Link } from 'react-router-dom'

import { resolveApiAssetUrl } from '../../../api/assetUrl'
import type { PublicStadiumSummary } from '../types/stadium'
import { fieldTypeLabels, formatAddress, formatPrice } from './stadiumFormatters'

interface StadiumCardProps {
  stadium: PublicStadiumSummary
}

export function StadiumCard({ stadium }: StadiumCardProps) {
  const address = formatAddress([stadium.address, stadium.ward, stadium.district, stadium.city])

  return (
    <article className="stadium-card">
      <div className="stadium-card__visual">
        {stadium.imageUrl
          ? <img src={resolveApiAssetUrl(stadium.imageUrl)} alt={`Ảnh đại diện ${stadium.name}`} loading="lazy" />
          : <span aria-hidden="true">FB</span>}
      </div>
      <div className="stadium-card__body">
        <div className="stadium-card__heading">
          <h2><Link to={`/fields/${stadium.id}`}>{stadium.name}</Link></h2>
          <strong>
            {stadium.minPrice == null ? formatPrice(stadium.minPrice) : `Từ ${formatPrice(stadium.minPrice)}`}
          </strong>
        </div>
        <p className="stadium-card__address">
          <span aria-hidden="true">⌖</span>
          {address || 'Địa chỉ đang cập nhật'}
        </p>
        <div className="stadium-card__types" aria-label="Loại sân">
          {stadium.fieldTypes.length > 0
            ? stadium.fieldTypes.map((fieldType) => <span key={fieldType}>{fieldTypeLabels[fieldType]}</span>)
            : <span>Loại sân đang cập nhật</span>}
        </div>
        <Link className="button button--secondary stadium-card__link" to={`/fields/${stadium.id}`}>
          Xem chi tiết
        </Link>
      </div>
    </article>
  )
}
