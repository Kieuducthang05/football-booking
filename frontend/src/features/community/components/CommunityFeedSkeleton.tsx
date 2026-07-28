export function CommunityFeedSkeleton() {
  return (
    <div className="community-feed-skeleton" role="status" aria-label="Đang tải bảng tin">
      {[1, 2].map((item) => (
        <div className="community-feed-skeleton__card" key={item}>
          <span className="skeleton-line skeleton-line--avatar" />
          <div>
            <span className="skeleton-line skeleton-line--short" />
            <span className="skeleton-line" />
            <span className="skeleton-line" />
            <span className="skeleton-media" />
          </div>
        </div>
      ))}
    </div>
  )
}
