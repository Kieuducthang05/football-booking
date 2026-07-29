import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { describe, expect, it, vi } from 'vitest'

import { StadiumListPage } from './StadiumListPage'
import { useStadiums } from '../hooks/useStadiums'

vi.mock('../hooks/useStadiums', () => ({
  useStadiums: vi.fn(),
}))

const mockedUseStadiums = vi.mocked(useStadiums)

function renderPage() {
  return render(
    <MemoryRouter initialEntries={['/fields']}>
      <StadiumListPage />
    </MemoryRouter>,
  )
}

describe('StadiumListPage states', () => {
  it('shows an empty state when the search returns no stadiums', () => {
    mockedUseStadiums.mockReturnValue({
      data: {
        content: [],
        page: 0,
        size: 12,
        totalElements: 0,
        totalPages: 0,
        first: true,
        last: true,
      },
      isPending: false,
      isError: false,
      refetch: vi.fn(),
    } as unknown as ReturnType<typeof useStadiums>)

    renderPage()

    expect(screen.getByRole('heading', { name: /Không tìm thấy sân/ })).toBeInTheDocument()
    expect(screen.getByText(/Thử thay đổi từ khóa/)).toBeInTheDocument()
    expect(screen.getAllByRole('button', { name: /Xóa bộ lọc/ })).toHaveLength(2)
    expect(screen.queryByText('Quận / huyện')).not.toBeInTheDocument()
    expect(mockedUseStadiums).toHaveBeenLastCalledWith(
      expect.not.objectContaining({ district: expect.anything() }),
    )
  })

  it('shows the API error and retries the stadium query', async () => {
    const refetch = vi.fn()
    mockedUseStadiums.mockReturnValue({
      data: undefined,
      isPending: false,
      isError: true,
      error: new Error('Stadium search is unavailable'),
      refetch,
    } as unknown as ReturnType<typeof useStadiums>)

    const user = userEvent.setup()
    renderPage()

    expect(screen.getByRole('alert')).toHaveTextContent('Stadium search is unavailable')
    await user.click(screen.getByRole('button', { name: /Thử lại/ }))
    expect(refetch).toHaveBeenCalledTimes(1)
  })
})
