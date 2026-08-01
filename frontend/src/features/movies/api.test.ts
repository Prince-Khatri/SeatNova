import { formatDuration, formatTaxonomy, getMovie, listMovies } from './api'

describe('movie display mapping', () => {
  it('formats durations without dangling minutes', () => {
    expect(formatDuration(169)).toBe('2h 49m')
    expect(formatDuration(120)).toBe('2h')
    expect(formatDuration(48)).toBe('48m')
  })

  it('turns backend taxonomy names into readable labels', () => {
    expect(formatTaxonomy([{ id: 1, name: 'SCI_FI' }, { id: 2, name: 'DRAMA' }]))
      .toBe('Sci Fi, Drama')
  })

  it('serializes supported catalog filters for the backend', async () => {
    const fetchMock = vi.spyOn(globalThis, 'fetch').mockResolvedValue(
      new Response('[]', {
        status: 200,
        headers: { 'Content-Type': 'application/json' },
      }),
    )

    await listMovies({ status: 'RUNNING', language: 'Hindi', genre: 'DRAMA' })

    expect(fetchMock.mock.calls[0][0]).toBe(
      '/api/movie-service/movies?status=RUNNING&language=Hindi&genre=DRAMA',
    )
  })

  it('requests an individual movie using its encoded id', async () => {
    const fetchMock = vi.spyOn(globalThis, 'fetch').mockResolvedValue(
      new Response('{}', {
        status: 200,
        headers: { 'Content-Type': 'application/json' },
      }),
    )

    await getMovie('movie/id')

    expect(fetchMock.mock.calls[0][0]).toBe('/api/movie-service/movies/movie%2Fid')
  })
})
