import { Link } from 'react-router-dom'

export function Brand() {
  return (
    <Link className="brand" to="/" aria-label="Football Booking - Trang chủ">
      <span className="brand__mark" aria-hidden="true">FB</span>
      <span>Football Booking</span>
    </Link>
  )
}
