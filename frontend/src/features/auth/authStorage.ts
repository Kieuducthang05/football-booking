interface StoredAuthTokens {
  accessToken: string
  refreshToken: string
}

const ACCESS_TOKEN_KEY = 'footballBooking.accessToken'
const REFRESH_TOKEN_KEY = 'footballBooking.refreshToken'
export const COMMUNITY_POST_DRAFT_KEY = 'community:post-draft'

function getSessionStorage(): Storage | null {
  if (typeof window === 'undefined') {
    return null
  }

  return window.sessionStorage
}

export function readAuthTokens(): StoredAuthTokens | null {
  try {
    const storage = getSessionStorage()
    const accessToken = storage?.getItem(ACCESS_TOKEN_KEY)
    const refreshToken = storage?.getItem(REFRESH_TOKEN_KEY)

    if (!accessToken || !refreshToken) {
      return null
    }

    return { accessToken, refreshToken }
  } catch {
    return null
  }
}

export function writeAuthTokens(tokens: StoredAuthTokens): void {
  try {
    const storage = getSessionStorage()
    storage?.setItem(ACCESS_TOKEN_KEY, tokens.accessToken)
    storage?.setItem(REFRESH_TOKEN_KEY, tokens.refreshToken)
  } catch {
    // Authentication remains available in memory if browser storage is unavailable.
  }
}

export function clearAuthTokens(): void {
  try {
    const storage = getSessionStorage()
    storage?.removeItem(ACCESS_TOKEN_KEY)
    storage?.removeItem(REFRESH_TOKEN_KEY)
    // Persisted private drafts must not survive logout or an identity change.
    storage?.removeItem(COMMUNITY_POST_DRAFT_KEY)
  } catch {
    // There is no persisted session to clear when browser storage is unavailable.
  }
}
