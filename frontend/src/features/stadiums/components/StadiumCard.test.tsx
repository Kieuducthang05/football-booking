import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'

import { apiClient } from '../../../api/apiClient'
import { StadiumCard } from './StadiumCard'

describe('StadiumCard', () => {
  const originalApiBaseUrl = apiClient.defaults.baseURL

  beforeEach(() => {
    apiClient.defaults.baseURL = 'http://localhost:8080'
  })

  afterEach(() => {
    apiClient.defaults.baseURL = originalApiBaseUrl
  })

  it('renders the stadium cover image returned by the search API', () => {
    render(
      <MemoryRouter>
        <StadiumCard stadium={{
          id: 12,
          name: 'Sân Trung Tâm',
          address: '123 Nguyễn Huệ',
          city: 'TP. Hồ Chí Minh',
          imageUrl: '/api/public/stadiums/12/cover-image?v=41',
          fieldTypes: ['FIVE_A_SIDE'],
          minPrice: 150000,
        }} />
      </MemoryRouter>,
    )

    const image = screen.getByRole('img', { name: 'Ảnh đại diện Sân Trung Tâm' })
    expect(image).toHaveAttribute(
      'src',
      'http://localhost:8080/api/public/stadiums/12/cover-image?v=41',
    )
  })
})
