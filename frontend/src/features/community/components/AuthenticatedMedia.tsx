import { useAuthenticatedMedia } from '../hooks/useAuthenticatedMedia'

interface AuthenticatedMediaProps {
  fileId: number
  alt: string
  className?: string
}

export function AuthenticatedMedia({
  fileId,
  alt,
  className,
}: AuthenticatedMediaProps) {
  const { source, error, isLoading } = useAuthenticatedMedia(fileId)

  if (isLoading) {
    return (
      <span
        className={`community-media-placeholder ${className ?? ''}`}
        role="status"
        aria-label="Đang tải ảnh"
      />
    )
  }

  if (error || !source) {
    return (
      <span
        className={`community-media-placeholder community-media-placeholder--error ${className ?? ''}`}
        role="img"
        aria-label={`${alt} (không thể tải)`}
      >
        Không thể tải ảnh
      </span>
    )
  }

  return <img className={className} src={source} alt={alt} loading="lazy" />
}
