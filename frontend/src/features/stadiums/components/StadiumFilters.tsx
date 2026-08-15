import { useEffect, useState, type FormEvent } from 'react'

import type { FieldType, StadiumSearchFilters } from '../types/stadium'
import { fieldTypeLabels } from './stadiumFormatters'

export interface StadiumFilterValues {
  keyword: string
  city: string
  fieldType: FieldType | ''
  minPrice: string
  maxPrice: string
  sort: string
}

interface StadiumFiltersProps {
  values: StadiumSearchFilters
  onApply: (values: StadiumFilterValues) => void
  onReset: () => void
}

function toFormValues(values: StadiumSearchFilters): StadiumFilterValues {
  return {
    keyword: values.keyword ?? '',
    city: values.city ?? '',
    fieldType: values.fieldType ?? '',
    minPrice: values.minPrice?.toString() ?? '',
    maxPrice: values.maxPrice?.toString() ?? '',
    sort: values.sort,
  }
}

export function StadiumFilters({ values, onApply, onReset }: StadiumFiltersProps) {
  const [formValues, setFormValues] = useState(() => toFormValues(values))
  const [validationMessage, setValidationMessage] = useState('')
  const [showAdvancedFilters, setShowAdvancedFilters] = useState(false)

  useEffect(() => {
    setFormValues(toFormValues(values))
    setValidationMessage('')
  }, [values])

  const updateValue = <Key extends keyof StadiumFilterValues>(key: Key, value: StadiumFilterValues[Key]) => {
    setFormValues((current) => ({ ...current, [key]: value }))
  }

  const handleSubmit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    const minPrice = formValues.minPrice === '' ? undefined : Number(formValues.minPrice)
    const maxPrice = formValues.maxPrice === '' ? undefined : Number(formValues.maxPrice)

    if (minPrice != null && maxPrice != null && minPrice > maxPrice) {
      setValidationMessage('Giá tối thiểu không được lớn hơn giá tối đa.')
      setShowAdvancedFilters(true)
      return
    }

    setValidationMessage('')
    onApply(formValues)
    setShowAdvancedFilters(false)
  }

  const handleReset = () => {
    setShowAdvancedFilters(false)
    onReset()
  }

  return (
    <form className="stadium-filters" onSubmit={handleSubmit}>
      <div className="stadium-filters__search">
        <label htmlFor="stadium-keyword">Tìm theo tên hoặc địa chỉ</label>
        <div className="stadium-filters__search-control">
          <input
            id="stadium-keyword"
            type="search"
            value={formValues.keyword}
            placeholder="Ví dụ: Sân Thể thao Trung Tâm"
            onChange={(event) => updateValue('keyword', event.target.value)}
          />
          <button className="button" type="submit">Tìm kiếm</button>
        </div>
      </div>

      <button
        className="button button--ghost stadium-filters__mobile-toggle"
        type="button"
        aria-expanded={showAdvancedFilters}
        aria-controls="stadium-advanced-filters"
        onClick={() => setShowAdvancedFilters((current) => !current)}
      >
        {showAdvancedFilters ? 'Ẩn bộ lọc nâng cao' : 'Bộ lọc nâng cao'}
      </button>

      <div
        id="stadium-advanced-filters"
        className={`stadium-filters__advanced${showAdvancedFilters ? ' stadium-filters__advanced--open' : ''}`}
      >
        <div className="stadium-filters__grid">
          <label>
            <span>Tỉnh / thành phố</span>
            <input value={formValues.city} placeholder="TP. Hồ Chí Minh" onChange={(event) => updateValue('city', event.target.value)} />
          </label>
          <label>
            <span>Loại sân</span>
            <select value={formValues.fieldType} onChange={(event) => updateValue('fieldType', event.target.value as FieldType | '')}>
              <option value="">Tất cả loại sân</option>
              {Object.entries(fieldTypeLabels).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
            </select>
          </label>
          <label>
            <span>Giá từ</span>
            <input type="number" min="0" step="10000" value={formValues.minPrice} placeholder="0" onChange={(event) => updateValue('minPrice', event.target.value)} />
          </label>
          <label>
            <span>Giá đến</span>
            <input type="number" min="0" step="10000" value={formValues.maxPrice} placeholder="1.000.000" onChange={(event) => updateValue('maxPrice', event.target.value)} />
          </label>
          <label>
            <span>Sắp xếp</span>
            <select value={formValues.sort} onChange={(event) => updateValue('sort', event.target.value)}>
              <option value="createdAt,desc">Mới nhất</option>
              <option value="name,asc">Tên A – Z</option>
              <option value="name,desc">Tên Z – A</option>
              <option value="minPrice,asc">Giá thấp đến cao</option>
              <option value="minPrice,desc">Giá cao đến thấp</option>
            </select>
          </label>
        </div>

        {validationMessage && <p className="stadium-filters__error" role="alert">{validationMessage}</p>}
        <div className="stadium-filters__actions">
          <button className="button button--ghost" type="button" onClick={handleReset}>Xóa bộ lọc</button>
          <button className="button" type="submit">Áp dụng bộ lọc</button>
        </div>
      </div>
    </form>
  )
}
