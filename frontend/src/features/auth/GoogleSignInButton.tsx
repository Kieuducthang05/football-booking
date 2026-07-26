import { useEffect, useRef } from 'react'

interface GoogleCredentialResponse {
  credential: string
}

interface GoogleIdentityApi {
  initialize: (options: {
    client_id: string
    callback: (response: GoogleCredentialResponse) => void
  }) => void
  renderButton: (
    parent: HTMLElement,
    options: {
      theme: 'outline'
      size: 'large'
      shape: 'rectangular'
      text: 'signin_with'
      width: number
    },
  ) => void
}

declare global {
  interface Window {
    google?: {
      accounts: {
        id: GoogleIdentityApi
      }
    }
  }
}

interface GoogleSignInButtonProps {
  clientId: string
  disabled?: boolean
  onCredential: (credential: string) => void
  onLoadError: () => void
}

let googleScriptPromise: Promise<void> | null = null

function loadGoogleIdentityScript(): Promise<void> {
  if (window.google?.accounts.id) {
    return Promise.resolve()
  }
  if (googleScriptPromise) {
    return googleScriptPromise
  }

  const pendingScript = new Promise<void>((resolve, reject) => {
    const existing = document.querySelector<HTMLScriptElement>(
      'script[data-football-booking-google-identity]',
    )
    if (existing) {
      existing.addEventListener('load', () => resolve(), { once: true })
      existing.addEventListener('error', () => reject(new Error('Google script failed')), { once: true })
      return
    }

    const script = document.createElement('script')
    script.src = 'https://accounts.google.com/gsi/client'
    script.async = true
    script.defer = true
    script.dataset.footballBookingGoogleIdentity = 'true'
    script.addEventListener('load', () => resolve(), { once: true })
    script.addEventListener('error', () => reject(new Error('Google script failed')), { once: true })
    document.head.append(script)
  }).catch((error) => {
    googleScriptPromise = null
    throw error
  })

  googleScriptPromise = pendingScript
  return pendingScript
}

export function GoogleSignInButton({
  clientId,
  disabled = false,
  onCredential,
  onLoadError,
}: GoogleSignInButtonProps) {
  const containerRef = useRef<HTMLDivElement>(null)
  const callbackRef = useRef(onCredential)
  callbackRef.current = onCredential

  useEffect(() => {
    let cancelled = false

    void loadGoogleIdentityScript()
      .then(() => {
        if (cancelled || !containerRef.current || !window.google) {
          return
        }
        containerRef.current.replaceChildren()
        window.google.accounts.id.initialize({
          client_id: clientId,
          callback: (response) => callbackRef.current(response.credential),
        })
        window.google.accounts.id.renderButton(containerRef.current, {
          theme: 'outline',
          size: 'large',
          shape: 'rectangular',
          text: 'signin_with',
          width: Math.min(400, containerRef.current.clientWidth || 400),
        })
      })
      .catch(() => {
        if (!cancelled) {
          onLoadError()
        }
      })

    return () => {
      cancelled = true
    }
  }, [clientId, onLoadError])

  return (
    <div
      className="google-sign-in"
      aria-label="Đăng nhập bằng Google"
      aria-disabled={disabled}
      ref={containerRef}
    />
  )
}
