import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { listMovies, type Movie } from './api'
import { BrowseMoviesPage } from './BrowseMoviesPage'

vi.mock('./api', async (importOriginal) => {
  const actual = await importOriginal<typeof import('./api')>()
  return { ...actual, listMovies: vi.fn() }
})

const actionMovie: Movie = {
  id: 'action-1',
  title: 'Last Horizon',
  description: 'An explorer faces the edge of the known universe.',
  duration: 165,
  releaseDate: '2026-07-20',
  certificate: 'UA',
  posterUrl: null,
  trailerUrl: null,
  status: 'RUNNING',
  genres: [{ id: 1, name: 'ACTION' }],
  languages: [{ id: 1, name: 'English' }],
}

const dramaMovie: Movie = {
  ...actionMovie,
  id: 'drama-1',
  title: 'Quiet Light',
  duration: 110,
  certificate: 'U',
  genres: [{ id: 2, name: 'DRAMA' }],
  languages: [{ id: 2, name: 'Hindi' }],
}

function renderCatalog(entry = '/movies') {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  })
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[entry]}>
        <BrowseMoviesPage />
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

describe('BrowseMoviesPage', () => {
  it('loads catalog movies and sends search and language filters to the API', async () => {
    vi.mocked(listMovies).mockResolvedValue([actionMovie, dramaMovie])
    const user = userEvent.setup()
    renderCatalog()

    expect(await screen.findAllByText('Last Horizon')).not.toHaveLength(0)
    await user.click(screen.getByRole('button', { name: 'Hindi' }))
    await waitFor(() => expect(listMovies).toHaveBeenLastCalledWith(
      expect.objectContaining({ language: 'Hindi' }),
    ))

    const search = screen.getByRole('textbox', { name: 'Search movie titles' })
    await user.type(search, 'quiet')
    await user.keyboard('{Enter}')
    await waitFor(() => expect(listMovies).toHaveBeenLastCalledWith(
      expect.objectContaining({ title: 'quiet' }),
    ))
  })

  it('applies certificate filters locally', async () => {
    vi.mocked(listMovies).mockResolvedValue([actionMovie, dramaMovie])
    const user = userEvent.setup()
    renderCatalog()

    await screen.findAllByText('Last Horizon')
    await user.click(screen.getByRole('button', { name: /^U$/ }))

    expect(screen.queryByText('Last Horizon')).not.toBeInTheDocument()
    expect(screen.getAllByText('Quiet Light')).not.toHaveLength(0)
  })

  it('renders recoverable error and empty states', async () => {
    vi.mocked(listMovies).mockRejectedValueOnce(new Error('offline'))
    const { unmount } = renderCatalog()
    expect(await screen.findByRole('alert')).toHaveTextContent('listings are unavailable')
    unmount()

    vi.mocked(listMovies).mockResolvedValue([])
    renderCatalog()
    expect(await screen.findByText('No matching movies')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Clear everything' })).toBeInTheDocument()
  })
})
