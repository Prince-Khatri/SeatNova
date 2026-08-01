import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom'
import { getMovies, type Movie } from '../movies/api'
import { HomePage } from './HomePage'

vi.mock('../movies/api', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../movies/api')>()
  return { ...actual, getMovies: vi.fn() }
})

const movie: Movie = {
  id: 'movie-1',
  title: 'Dune Part Two',
  description: 'Paul Atreides joins the Fremen.',
  duration: 166,
  releaseDate: '2026-07-10',
  certificate: 'UA',
  posterUrl: null,
  trailerUrl: null,
  status: 'RUNNING',
  genres: [{ id: 1, name: 'SCI_FI' }],
  languages: [{ id: 1, name: 'English' }],
}

function SearchResult() {
  const location = useLocation()
  return <p>Search route: {location.search}</p>
}

function renderHome() {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  })
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={['/']}>
        <Routes>
          <Route element={<HomePage />} path="/" />
          <Route element={<SearchResult />} path="/movies" />
          <Route element={<p>Movie details</p>} path="/movies/:movieId" />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

describe('HomePage', () => {
  it('renders API movies and sends searches to the catalog route', async () => {
    vi.mocked(getMovies).mockImplementation(async (status) =>
      status === 'RUNNING' ? [movie] : [{ ...movie, id: 'movie-2', status: 'UPCOMING' }],
    )
    const user = userEvent.setup()
    renderHome()

    expect(await screen.findAllByText('Dune Part Two')).not.toHaveLength(0)
    await user.type(screen.getByPlaceholderText('Search for a movie…'), 'space opera')
    await user.keyboard('{Enter}')

    expect(screen.getByText('Search route: ?search=space%20opera')).toBeInTheDocument()
  })

  it('offers a retry when running movies fail', async () => {
    vi.mocked(getMovies).mockImplementation(async (status) => {
      if (status === 'RUNNING') throw new Error('offline')
      return []
    })
    renderHome()

    expect(await screen.findByRole('alert')).toHaveTextContent('projector needs a moment')
    expect(screen.getByRole('button', { name: 'Try again' })).toBeInTheDocument()
  })

  it('shows an intentional empty state', async () => {
    vi.mocked(getMovies).mockResolvedValue([])
    renderHome()

    expect(await screen.findByText('No trending movies are listed yet.')).toBeInTheDocument()
    expect(screen.getByText('No upcoming releases have been announced.')).toBeInTheDocument()
  })
})
