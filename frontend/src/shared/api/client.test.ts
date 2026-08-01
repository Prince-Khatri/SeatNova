import { apiRequest, configureApiAuth } from './client'

describe('apiRequest', () => {
  it('injects the current bearer token', async () => {
    configureApiAuth(async () => 'fresh-token')
    const fetchMock = vi.spyOn(globalThis, 'fetch').mockResolvedValue(
      new Response(JSON.stringify({ ok: true }), {
        status: 200,
        headers: { 'Content-Type': 'application/json' },
      }),
    )

    await apiRequest('/movie-service/movies')

    const [, init] = fetchMock.mock.calls[0]
    expect(new Headers(init?.headers).get('Authorization')).toBe('Bearer fresh-token')
  })

  it('surfaces non-successful responses', async () => {
    configureApiAuth(async () => undefined)
    vi.spyOn(globalThis, 'fetch').mockResolvedValue(
      new Response('Service unavailable', { status: 503 }),
    )

    await expect(apiRequest('/movie-service/movies')).rejects.toMatchObject({
      message: 'Service unavailable',
      status: 503,
    })
  })
})
