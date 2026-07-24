import { Link } from 'react-router-dom'

import { PageContainer } from '../../../components/layout'

interface OwnerRoutePlaceholderPageProps {
  title: string
  description: string
}

export function OwnerRoutePlaceholderPage({
  title,
  description,
}: OwnerRoutePlaceholderPageProps) {
  return (
    <PageContainer className="owner-placeholder-page">
      <p className="page-eyebrow">Khu vực chủ sân</p>
      <h1>{title}</h1>
      <div className="owner-placeholder-card">
        <h2>Route đã sẵn sàng</h2>
        <p>{description}</p>
        <p className="owner-placeholder-card__todo">
          TODO: triển khai chức năng chi tiết trong task riêng.
        </p>
        <Link className="button button--secondary" to="/owner">
          Về dashboard
        </Link>
      </div>
    </PageContainer>
  )
}
