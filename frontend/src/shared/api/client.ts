import { env } from '../config/env'

type TokenProvider = () => Promise<string | undefined>
let tokenProvider: TokenProvider = async () => undefined

export function configureApiAuth(provider: TokenProvider) {
  tokenProvider = provider
}

export class ApiError extends Error {
  readonly status: number

  constructor(message: string, status: number) {
    super(message)
    this.status = status
  }
}

export async function apiRequest<T>(
  path: string,
  init: RequestInit = {},
): Promise<T> {
  const token = await tokenProvider()
  const headers = new Headers(init.headers)
  headers.set('Accept', 'application/json')
  if (init.body) headers.set('Content-Type', 'application/json')
  if (token) headers.set('Authorization', `Bearer ${token}`)

  const response = await fetch(`${env.apiBaseUrl}${path}`, { ...init, headers })
  if (!response.ok) {
    const detail = await response.text()
    throw new ApiError(detail || 'SeatNova could not complete the request.', response.status)
  }

  if (response.status === 204) return undefined as T
  return response.json() as Promise<T>
}
