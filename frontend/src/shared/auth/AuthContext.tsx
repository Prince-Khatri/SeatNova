/* eslint-disable react-refresh/only-export-components */
import Keycloak, { type KeycloakProfile } from 'keycloak-js'
import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
  type PropsWithChildren,
} from 'react'
import { env } from '../config/env'

const keycloak = new Keycloak({
  url: env.keycloakUrl,
  realm: env.keycloakRealm,
  clientId: env.keycloakClientId,
})
// Temporary local testing identity while authentication enforcement is disabled.
const localTestUserId = '11111111-1111-1111-1111-111111111111'
let initPromise: Promise<boolean> | undefined

function initializeKeycloak() {
  initPromise ??= keycloak.init({
    onLoad: 'check-sso',
    pkceMethod: 'S256',
    checkLoginIframe: false,
  }).catch((error: unknown) => {
    initPromise = undefined
    throw error
  })
  return initPromise
}

type AuthErrorKind = 'initialization' | 'login' | 'token-refresh'

type AuthError = {
  kind: AuthErrorKind
  message: string
}

type AuthState = {
  initialized: boolean
  authenticated: boolean
  profile: KeycloakProfile | null
  userId: string | null
  error: AuthError | null
  login: () => Promise<void>
  logout: () => Promise<void>
  retry: () => Promise<void>
  getAccessToken: () => Promise<string | undefined>
}

const AuthContext = createContext<AuthState | null>(null)

export function AuthProvider({ children }: PropsWithChildren) {
  const [initialized, setInitialized] = useState(false)
  const [authenticated, setAuthenticated] = useState(false)
  const [profile, setProfile] = useState<KeycloakProfile | null>(null)
  const [error, setError] = useState<AuthError | null>(null)

  const initialize = useCallback(async () => {
    setInitialized(false)
    setError(null)
    try {
      const isAuthenticated = await initializeKeycloak()
      setAuthenticated(isAuthenticated)
      setProfile(isAuthenticated ? await keycloak.loadUserProfile() : null)
    } catch {
      setAuthenticated(false)
      setProfile(null)
      setError({
        kind: 'initialization',
        message: 'We could not connect to the sign-in service.',
      })
    } finally {
      setInitialized(true)
    }
  }, [])

  useEffect(() => {
    void initialize()

    keycloak.onAuthLogout = () => {
      setAuthenticated(false)
      setProfile(null)
      setError(null)
    }

    return () => {
      keycloak.onAuthLogout = undefined
    }
  }, [initialize])

  const login = useCallback(async () => {
    setError(null)
    try {
      await keycloak.login({ redirectUri: window.location.href })
    } catch {
      setError({
        kind: 'login',
        message: 'Sign in could not be started. Please try again.',
      })
    }
  }, [])

  const logout = useCallback(async () => {
    await keycloak.logout({ redirectUri: window.location.origin })
  }, [])

  const refreshToken = useCallback(async () => {
    if (!keycloak.authenticated) return undefined
    try {
      await keycloak.updateToken(30)
      setError(null)
      return keycloak.token
    } catch {
      setError({
        kind: 'token-refresh',
        message: 'Your session could not be refreshed.',
      })
      throw new Error('Keycloak token refresh failed')
    }
  }, [])

  const retry = useCallback(async () => {
    if (!initialized || error?.kind === 'initialization') {
      await initialize()
      return
    }

    if (error?.kind === 'token-refresh') {
      try {
        await keycloak.updateToken(-1)
        setError(null)
      } catch {
        setError({
          kind: 'token-refresh',
          message: 'Your session still cannot be refreshed. Please sign in again.',
        })
      }
      return
    }

    await login()
  }, [error?.kind, initialize, initialized, login])

  const value = useMemo(
    () => {
      const profileId = profile && 'id' in profile && typeof profile.id === 'string'
        ? profile.id
        : null

      return {
      initialized,
      authenticated,
      profile,
      userId: keycloak.tokenParsed?.sub ?? profileId ?? localTestUserId,
      error,
      login,
      logout,
      retry,
      getAccessToken: refreshToken,
      }
    },
    [authenticated, error, initialized, login, logout, profile, refreshToken, retry],
  )

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

export function useAuth() {
  const context = useContext(AuthContext)
  if (!context) throw new Error('useAuth must be used within AuthProvider')
  return context
}

export function RequireAuth({ children }: PropsWithChildren) {
  const { initialized, authenticated, error, login, retry } = useAuth()

  useEffect(() => {
    if (initialized && !authenticated && !error) void login()
  }, [authenticated, error, initialized, login])

  if (error) {
    return (
      <main className="grid min-h-screen place-items-center bg-canvas px-6 text-center">
        <div role="alert" className="max-w-md">
          <h1 className="font-display text-2xl font-bold text-ink">
            Sign-in needs your attention
          </h1>
          <p className="mt-3 text-sm text-muted">{error.message}</p>
          <div className="mt-6 flex flex-wrap justify-center gap-3">
            <button className="focus-ring rounded-xl bg-brand px-5 py-3 text-sm font-semibold text-white" onClick={() => void retry()} type="button">
              Try again
            </button>
            <button className="focus-ring rounded-xl border border-white/15 px-5 py-3 text-sm font-semibold text-ink" onClick={() => void login()} type="button">
              Sign in
            </button>
          </div>
        </div>
      </main>
    )
  }

  if (!initialized || !authenticated) {
    return (
      <main className="grid min-h-screen place-items-center bg-canvas px-6 text-center">
        <div>
          <div className="mx-auto mb-5 h-10 w-10 animate-spin rounded-full border-2 border-white/15 border-t-brand" />
          <h1 className="font-display text-xl font-bold text-ink">
            Preparing your cinema
          </h1>
          <p className="mt-2 text-sm text-muted">
            Securely connecting to SeatNova…
          </p>
        </div>
      </main>
    )
  }

  return children
}
