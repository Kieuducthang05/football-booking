import { useMemo } from 'react'
import { useSearchParams } from 'react-router-dom'

import { PageContainer } from '../../../components/layout'
import { EmptyState, ErrorMessage, LoadingSpinner, Pagination } from '../../../components/ui'
import { StadiumCard } from '../components/StadiumCard'
import { StadiumFilters, type StadiumFilterValues } from '../components/StadiumFilters'
import { useStadiums } from '../hooks/useStadiums'
import type { FieldType, StadiumSearchFilters } from '../types/stadium'

const DEFAULT_PAGE_SIZE = 12
const DEFAULT_SORT = 'createdAt,desc'
const fieldTypes: FieldType[] = ['FIVE_A_SIDE', 'SEVEN_A_SIDE', 'ELEVEN_A_SIDE']

function readPositiveInteger(value: string | null, fallback: number) {
  const parsed = Number(value)
  return Number.isInteger(parsed) && parsed > 0 ? parsed : fallback
}

function readPrice(value: string | null) {
  if (!value) return undefined
  const parsed = Number(value)
  return Number.isFinite(parsed) && parsed >= 0 ? parsed : undefined
}

function readFieldType(value: string | null) {
  return fieldTypes.find((fieldType) => fieldType === value)
}

function readFilters(searchParams: URLSearchParams): StadiumSearchFilters {
  const page = readPositiveInteger(searchParams.get('page'), 1)
  const keyword = searchParams.get('keyword')?.trim() || undefined
  const city = searchParams.get('city')?.trim() || undefined
  const district = searchParams.get('district')?.trim() || undefined

  return {
    keyword,
    city,
    district,
    fieldType: readFieldType(searchParams.get('fieldType')),
    minPrice: readPrice(searchParams.get('minPrice')),
    maxPrice: readPrice(searchParams.get('maxPrice')),
    page: page - 1,
    size: DEFAULT_PAGE_SIZE,
    sort: searchParams.get('sort') || DEFAULT_SORT,
  }
}

function setOptionalParam(params: URLSearchParams, key: string, value: string | undefined) {
  const normalizedValue = value?.trim()
  if (normalizedValue) params.set(key, normalizedValue)
  else params.delete(key)
}

export function StadiumListPage() {
  const [searchParams, setSearchParams] = useSearchParams()
  const filters = useMemo(() => readFilters(searchParams), [searchParams])
  const stadiumsQuery = useStadiums(filters)

  const applyFilters = (values: StadiumFilterValues) => {
    const nextParams = new URLSearchParams()
    setOptionalParam(nextParams, 'keyword', values.keyword)
    setOptionalParam(nextParams, 'city', values.city)
    setOptionalParam(nextParams, 'district', values.district)
    setOptionalParam(nextParams, 'fieldType', values.fieldType)
    setOptionalParam(nextParams, 'minPrice', values.minPrice)
    setOptionalParam(nextParams, 'maxPrice', values.maxPrice)
    if (values.sort !== DEFAULT_SORT) nextParams.set('sort', values.sort)
    setSearchParams(nextParams)
  }

  const changePage = (page: number) => {
    const nextParams = new URLSearchParams(searchParams)
    if (page === 1) nextParams.delete('page')
    else nextParams.set('page', String(page))
    setSearchParams(nextParams)
    window.scrollTo({ top: 0, behavior: 'smooth' })
  }

  const errorMessage = stadiumsQuery.error instanceof Error
    ? stadiumsQuery.error.message
    : 'Không thể tải danh sách sân.'

  return (
    <PageContainer className="stadium-list-page">
      <header className="stadium-list-page__header">
        <p className="page-eyebrow">Khám phá sân bóng</p>
        <h1>Tìm sân phù hợp với bạn</h1>
        <p>Lọc theo khu vực, loại sân và mức giá mong muốn.</p>
      </header>

      <StadiumFilters values={filters} onApply={applyFilters} onReset={() => setSearchParams({})} />

      {stadiumsQuery.isPending && <LoadingSpinner label="Đang tìm sân phù hợp..." size="large" />}
      {stadiumsQuery.isError && <ErrorMessage message={errorMessage} onRetry={() => void stadiumsQuery.refetch()} />}

      {stadiumsQuery.data && (
        <section className="stadium-results" aria-labelledby="stadium-results-title" aria-busy={stadiumsQuery.isFetching}>
          <div className="stadium-results__heading">
            <div>
              <h2 id="stadium-results-title">Danh sách sân</h2>
              <p>{stadiumsQuery.data.totalElements.toLocaleString('vi-VN')} kết quả</p>
            </div>
            {stadiumsQuery.isFetching && <span className="stadium-results__refreshing">Đang cập nhật...</span>}
          </div>

          {stadiumsQuery.data.content.length === 0 ? (
            <EmptyState
              title="Không tìm thấy sân"
              description="Thử thay đổi từ khóa hoặc xóa bớt bộ lọc để xem thêm kết quả."
              action={<button className="button button--secondary" type="button" onClick={() => setSearchParams({})}>Xóa bộ lọc</button>}
            />
          ) : (
            <>
              <div className="stadium-grid">
                {stadiumsQuery.data.content.map((stadium) => <StadiumCard key={stadium.id} stadium={stadium} />)}
              </div>
              <Pagination
                currentPage={stadiumsQuery.data.page + 1}
                totalPages={stadiumsQuery.data.totalPages}
                onPageChange={changePage}
                siblingCount={2}
              />
            </>
          )}
        </section>
      )}
    </PageContainer>
  )
}
