import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { getMovie, type Movie } from './api'
import { MovieDetailsPage } from './MovieDetailsPage'

vi.mock('./api', async (importOriginal) => {
  const actual = await importOriginal<typeof import('./api')>()
  return { ...actual, getMovie: vi.fn() }
})

const movie: Movie = {
  id: 'movie-42',
  title: 'The Last Nebula',
  description: 'A crew crosses the final frontier to save their home.',
  duration: 165,
  releaseDate: '2026-07-18',
  certificate: 'PG_13',
  posterUrl: null,
  trailerUrl: 'https://example.com/trailer',
  status: 'RUNNING',
  genres: [{ id: 1, name: 'SCI_FI' }, { id: 2, name: 'ACTION' }],
  languages: [{ id: 1, name: 'English' }, { id: 2, name: 'Hindi' }],
}

function renderDetails() {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  })
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={['/movies/movie-42']}>
        <Routes>
          <Route element={<MovieDetailsPage />} path="/movies/:movieId" />
          <Route element={<p>Theatre route</p>} path="/movies/:movieId/theatres" />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

describe('MovieDetailsPage', () => {
  it('loads and presents a movie from the route id', async () => {
    vi.mocked(getMovie).mockResolvedValue(movie)
    renderDetails()

    expect(await screen.findAllByText('The Last Nebula')).not.toHaveLength(0)
    expect(getMovie).toHaveBeenCalledWith('movie-42')
    expect(screen.getByText(movie.description)).toBeInTheDocument()
    expect(screen.getAllByText('2h 45m')).not.toHaveLength(0)
    expect(screen.getByRole('link', { name: /watch the last nebula trailer/i })).toHaveAttribute(
      'href',
      movie.trailerUrl,
    )
  })

  it('supports the watchlist interaction and booking route', async () => {
    vi.mocked(getMovie).mockResolvedValue(movie)
    const user = userEvent.setup()
    renderDetails()

    const watchlist = await screen.findByRole('button', { name: 'Add to watchlist' })
    await user.click(watchlist)
    expect(screen.getByRole('button', { name: 'Saved to watchlist' })).toHaveAttribute('aria-pressed', 'true')

    const bookingLinks = screen.getAllByRole('link', { name: /book tickets/i })
    expect(bookingLinks[0]).toHaveAttribute('href', '/movies/movie-42/theatres')
  })

  it('shows a recoverable error when the movie cannot load', async () => {
    vi.mocked(getMovie).mockRejectedValue(new Error('not found'))
    renderDetails()

    expect(await screen.findByRole('alert')).toHaveTextContent('Movie not available')
    expect(screen.getByRole('button', { name: 'Try again' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Browse movies' })).toHaveAttribute('href', '/movies')
  })
})
