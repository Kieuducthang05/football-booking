import type { CommunityMedia } from '../types/community'
import { AuthenticatedMedia } from './AuthenticatedMedia'

interface PostMediaGalleryProps {
  media: CommunityMedia[]
  authorName: string
}

export function PostMediaGallery({ media, authorName }: PostMediaGalleryProps) {
  if (media.length === 0) return null

  return (
    <div
      className={`community-media-grid community-media-grid--${Math.min(media.length, 4)}`}
      aria-label={`${media.length} ảnh trong bài viết`}
    >
      {media.slice(0, 4).map((item, index) => (
        <figure className="community-media-grid__item" key={item.id}>
          <AuthenticatedMedia
            fileId={item.id}
            alt={`Ảnh ${index + 1} của ${authorName}`}
          />
          {index === 3 && media.length > 4 && (
            <figcaption aria-label={`Còn ${media.length - 4} ảnh`}>
              +{media.length - 4}
            </figcaption>
          )}
        </figure>
      ))}
    </div>
  )
}
