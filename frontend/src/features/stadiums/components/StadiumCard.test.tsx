import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'

afterEach(() => {
  vi.unstubAllEnvs()
  vi.resetModules()
})

describe('StadiumCard', () => {
  it.each([
    ['', window.location.origin],
    ['http://localhost:8080', 'http://localhost:8080'],
  ])('resolves the search cover with API base "%s"', async (base, origin) => {
    vi.stubEnv('VITE_API_BASE_URL', base)
    const { StadiumCard } = await import('./StadiumCard')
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
      `${origin}/api/public/stadiums/12/cover-image?v=41`,
    )
  })
})
