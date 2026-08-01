import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'

const keycloakMock = vi.hoisted(() => ({
  authenticated: false,
  token: undefined as string | undefined,
  tokenParsed: undefined as { sub?: string } | undefined,
  init: vi.fn().mockResolvedValue(false),
  login: vi.fn().mockResolvedValue(undefined),
  logout: vi.fn().mockResolvedValue(undefined),
  updateToken: vi.fn().mockResolvedValue(false),
  loadUserProfile: vi.fn(),
  onAuthLogout: undefined as (() => void) | undefined,
}))

vi.mock('keycloak-js', () => ({
  default: class KeycloakMock {
    constructor() {
      return keycloakMock
    }
  },
}))

describe('RequireAuth', () => {
  beforeEach(() => {
    vi.resetModules()
    keycloakMock.authenticated = false
    keycloakMock.token = undefined
    keycloakMock.tokenParsed = undefined
    keycloakMock.init.mockReset().mockResolvedValue(false)
    keycloakMock.login.mockReset().mockResolvedValue(undefined)
    keycloakMock.logout.mockReset().mockResolvedValue(undefined)
    keycloakMock.updateToken.mockReset().mockResolvedValue(false)
    keycloakMock.loadUserProfile.mockReset().mockResolvedValue({})
    keycloakMock.onAuthLogout = undefined
  })

  it('starts the PKCE sign-in flow instead of rendering protected content', async () => {
    const { AuthProvider, RequireAuth } = await import('./AuthContext')
    render(
      <AuthProvider>
        <RequireAuth>
          <p>Protected home</p>
        </RequireAuth>
      </AuthProvider>,
    )

    await waitFor(() => expect(keycloakMock.login).toHaveBeenCalled())
    expect(document.body).not.toHaveTextContent('Protected home')
  })

  it('shows an initialization error and retries Keycloak setup', async () => {
    keycloakMock.init
      .mockRejectedValueOnce(new Error('identity provider unavailable'))
      .mockResolvedValueOnce(false)
    const { AuthProvider, RequireAuth } = await import('./AuthContext')
    const user = userEvent.setup()

    render(
      <AuthProvider>
        <RequireAuth>
          <p>Protected home</p>
        </RequireAuth>
      </AuthProvider>,
    )

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'could not connect to the sign-in service',
    )
    await user.click(screen.getByRole('button', { name: 'Try again' }))

    await waitFor(() => expect(keycloakMock.init).toHaveBeenCalledTimes(2))
    await waitFor(() => expect(keycloakMock.login).toHaveBeenCalled())
  })

  it('shows token refresh failures and lets the user retry the session', async () => {
    keycloakMock.authenticated = true
    keycloakMock.token = 'access-token'
    keycloakMock.init.mockResolvedValue(true)
    keycloakMock.updateToken.mockRejectedValueOnce(new Error('refresh failed'))
    const { AuthProvider, RequireAuth, useAuth } = await import('./AuthContext')
    const user = userEvent.setup()

    function TokenConsumer() {
      const { getAccessToken } = useAuth()
      return (
        <button onClick={() => void getAccessToken().catch(() => undefined)} type="button">
          Call API
        </button>
      )
    }

    render(
      <AuthProvider>
        <RequireAuth>
          <TokenConsumer />
        </RequireAuth>
      </AuthProvider>,
    )

    await user.click(await screen.findByRole('button', { name: 'Call API' }))
    expect(await screen.findByRole('alert')).toHaveTextContent(
      'session could not be refreshed',
    )

    await user.click(screen.getByRole('button', { name: 'Try again' }))
    expect(await screen.findByRole('button', { name: 'Call API' })).toBeInTheDocument()
    expect(keycloakMock.updateToken).toHaveBeenLastCalledWith(-1)
  })

  it('exposes the stable Keycloak subject as the booking user id', async () => {
    keycloakMock.authenticated = true
    keycloakMock.token = 'access-token'
    keycloakMock.tokenParsed = { sub: 'user-uuid' }
    keycloakMock.init.mockResolvedValue(true)
    const { AuthProvider, RequireAuth, useAuth } = await import('./AuthContext')

    function UserConsumer() {
      const { userId } = useAuth()
      return <p>User: {userId}</p>
    }

    render(
      <AuthProvider>
        <RequireAuth>
          <UserConsumer />
        </RequireAuth>
      </AuthProvider>,
    )

    expect(await screen.findByText('User: user-uuid')).toBeInTheDocument()
  })
})
