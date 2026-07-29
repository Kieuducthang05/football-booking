import { Link } from 'react-router-dom'

import { resolveApiAssetUrl } from '../../../api/assetUrl'
import { ChatLauncher } from '../../chat'
import type { CommunityPost } from '../types/community'
import { formatCommunityTime, roleLabels } from './communityFormatters'

interface PostHeaderProps {
  post: CommunityPost
  onEdit: () => void
  onDelete: () => void
  onReport: () => void
}

export function PostHeader({
  post,
  onEdit,
  onDelete,
  onReport,
}: PostHeaderProps) {
  const canMessage = post.permissions.canReport
  const hasMenu = post.permissions.canEdit
    || post.permissions.canDelete
    || post.permissions.canReport
    || canMessage
  const initial = post.author.fullName.trim().charAt(0).toLocaleUpperCase('vi-VN') || '?'

  return (
    <header className="post-header">
      <div className="community-avatar" aria-hidden="true">
        {post.author.avatarUrl
          ? <img src={resolveApiAssetUrl(post.author.avatarUrl)} alt="" />
          : <span>{initial}</span>}
      </div>
      <div className="post-header__identity">
        <strong>{post.author.fullName}</strong>
        <span>
          {roleLabels[post.author.role]} ·{' '}
          <Link to={`/community/posts/${post.id}`}>
            <time dateTime={post.createdAt}>{formatCommunityTime(post.createdAt)}</time>
          </Link>
          {post.editedAt && ' · Đã chỉnh sửa'}
        </span>
      </div>
      {hasMenu && (
        <details className="post-menu">
          <summary aria-label="Mở menu bài viết">•••</summary>
          <div className="post-menu__items">
            {post.permissions.canEdit && (
              <button type="button" onClick={onEdit}>Chỉnh sửa</button>
            )}
            {post.permissions.canDelete && (
              <button type="button" className="post-menu__danger" onClick={onDelete}>
                Xóa bài
              </button>
            )}
            {post.permissions.canReport && (
              <button type="button" onClick={onReport}>Báo cáo</button>
            )}
            {canMessage && (
              <ChatLauncher
                otherUserId={post.author.id}
                context={{ type: 'COMMUNITY_POST', id: post.id }}
                label="Nhắn tin"
                className="post-menu__chat"
              />
            )}
          </div>
        </details>
      )}
    </header>
  )
}
