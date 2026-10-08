import 'axios'

declare module 'axios' {
  export interface AxiosRequestConfig {
    skipAuthRefresh?: boolean
    authRetry?: boolean
    authSessionGeneration?: number
  }

  export interface InternalAxiosRequestConfig {
    skipAuthRefresh?: boolean
    authRetry?: boolean
    authSessionGeneration?: number
  }
}
