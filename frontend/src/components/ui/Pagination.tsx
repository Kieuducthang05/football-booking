interface PaginationProps {
  currentPage: number
  totalPages: number
  onPageChange: (page: number) => void
  siblingCount?: number
}

function getVisiblePages(currentPage: number, totalPages: number, siblingCount: number) {
  const start = Math.max(1, currentPage - siblingCount)
  const end = Math.min(totalPages, currentPage + siblingCount)
  return Array.from({ length: end - start + 1 }, (_, index) => start + index)
}

export function Pagination({ currentPage, totalPages, onPageChange, siblingCount = 1 }: PaginationProps) {
  if (totalPages <= 1) return null
  const safePage = Math.min(Math.max(currentPage, 1), totalPages)
  const pages = getVisiblePages(safePage, totalPages, siblingCount)

  return (
    <nav className="pagination" aria-label="Phân trang">
      <button className="pagination__button" type="button" disabled={safePage === 1} onClick={() => onPageChange(safePage - 1)} aria-label="Trang trước">‹</button>
      {pages[0] > 1 && <span className="pagination__ellipsis" aria-hidden="true">…</span>}
      {pages.map((page) => (
        <button
          className={`pagination__button ${page === safePage ? 'pagination__button--active' : ''}`}
          type="button"
          key={page}
          aria-label={`Trang ${page}`}
          aria-current={page === safePage ? 'page' : undefined}
          onClick={() => onPageChange(page)}
        >
          {page}
        </button>
      ))}
      {pages.at(-1)! < totalPages && <span className="pagination__ellipsis" aria-hidden="true">…</span>}
      <button className="pagination__button" type="button" disabled={safePage === totalPages} onClick={() => onPageChange(safePage + 1)} aria-label="Trang sau">›</button>
    </nav>
  )
}
