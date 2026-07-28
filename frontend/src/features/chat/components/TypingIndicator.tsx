interface TypingIndicatorProps {
  userName: string
}

export function TypingIndicator({ userName }: TypingIndicatorProps) {
  return (
    <div className="typing-indicator" role="status">
      <span>{userName} đang nhập</span>
      <span aria-hidden="true">•••</span>
    </div>
  )
}
