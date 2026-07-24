interface OverlapWarningProps {
  message?: string
}

export function OverlapWarning({
  message = 'Khung giờ và thời gian áp dụng đang trùng với một bảng giá hoạt động khác. Hãy điều chỉnh rule rồi thử lại.',
}: OverlapWarningProps) {
  return (
    <div className="owner-overlap-warning" role="alert">
      <span aria-hidden="true">!</span>
      <div>
        <strong>Bảng giá bị trùng</strong>
        <p>{message}</p>
      </div>
    </div>
  )
}
