import { useCallback, useEffect, useRef } from 'react'

import { useChat } from './useChat'

const TYPING_THROTTLE_MILLIS = 2_000
const TYPING_STOP_MILLIS = 5_000

export function useTyping(conversationId: number) {
  const { sendTyping } = useChat()
  const lastStartedAtRef = useRef(0)
  const stopTimerRef = useRef<number | undefined>(undefined)

  const stop = useCallback(() => {
    if (stopTimerRef.current !== undefined) {
      window.clearTimeout(stopTimerRef.current)
      stopTimerRef.current = undefined
    }
    sendTyping(conversationId, false)
    lastStartedAtRef.current = 0
  }, [conversationId, sendTyping])

  const changed = useCallback((hasContent: boolean) => {
    if (!hasContent) {
      stop()
      return
    }

    const now = Date.now()
    if (now - lastStartedAtRef.current >= TYPING_THROTTLE_MILLIS) {
      if (sendTyping(conversationId, true)) {
        lastStartedAtRef.current = now
      }
    }
    if (stopTimerRef.current !== undefined) {
      window.clearTimeout(stopTimerRef.current)
    }
    stopTimerRef.current = window.setTimeout(stop, TYPING_STOP_MILLIS)
  }, [conversationId, sendTyping, stop])

  useEffect(() => stop, [stop])

  return { changed, stop }
}
