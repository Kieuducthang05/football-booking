const googleMapsHosts = new Set([
  'maps.app.goo.gl',
  'maps.google.com',
  'www.google.com',
])

function parseHttpsUrl(value: string | null | undefined): URL | null {
  const address = value?.trim()
  if (!address || !/^https:\/\/[^/?#\\]/i.test(address) || /[\\\s]/.test(address)) {
    return null
  }

  try {
    const url = new URL(address)
    return url.hostname && !url.username && !url.password ? url : null
  } catch {
    return null
  }
}

export function getEvidenceUrl(value: string | null | undefined): string | null {
  return parseHttpsUrl(value)?.href ?? null
}

export function getGoogleMapsUrl(value: string | null | undefined): string | null {
  const url = parseHttpsUrl(value)
  return url && googleMapsHosts.has(url.hostname) ? url.href : null
}
