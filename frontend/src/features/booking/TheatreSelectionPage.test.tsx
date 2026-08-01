import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { getMovie } from '../movies/api'
import { listShowOptions, type ShowAvailability } from './api'
import { TheatreSelectionPage } from './TheatreSelectionPage'

vi.mock('../movies/api', () => ({ getMovie: vi.fn() }))
vi.mock('./api', () => ({ listShowOptions: vi.fn() }))

const option: ShowAvailability = {
  show: {
    id: 'show-1',
    movieId: 'movie-1',
    startTime: '2099-08-02T18:00:00',
    endTime: '2099-08-02T20:30:00',
    language: 'Hindi',
    basePrice: 250,
    status: 'ACTIVE',
  },
  theatre: { id: 'theatre-1', name: 'Nova Cinema', city: 'Delhi', address: 'MG Road' },
  screen: { id: 'screen-1', name: 'Screen 2', totalSeats: 2 },
  seats: [
    { id: 'seat-1', rowLabel: 'A', seatNumber: 1, seatType: 'STANDARD', status: 'AVAILABLE', price: 250 },
    { id: 'seat-2', rowLabel: 'A', seatNumber: 2, seatType: 'STANDARD', status: 'BOOKED', price: 250 },
  ],
}

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={['/movies/movie-1/theatres']}>
        <Routes>
          <Route element={<TheatreSelectionPage />} path="/movies/:movieId/theatres" />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

describe('TheatreSelectionPage', () => {
  beforeEach(() => {
    vi.mocked(getMovie).mockResolvedValue({ id: 'movie-1', title: 'Orbit', status: 'RUNNING' } as never)
  })

  it('presents backend-supported theatre data and routes to seat selection', async () => {
    vi.mocked(listShowOptions).mockResolvedValue([option])
    renderPage()

    expect(await screen.findByRole('heading', { name: 'Orbit' })).toBeInTheDocument()
    expect(screen.getByText('Nova Cinema')).toBeInTheDocument()
    expect(screen.getByText('MG Road, Delhi')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /screen 2, 1 seats available/i })).toHaveAttribute(
      'href',
      '/shows/show-1/seats',
    )
    expect(screen.queryByText(/rating|amenities|km away/i)).not.toBeInTheDocument()
  })

  it('shows an empty state when there are no active shows', async () => {
    vi.mocked(listShowOptions).mockResolvedValue([])
    renderPage()
    expect(await screen.findByText('No active shows yet')).toBeInTheDocument()
  })

  it('offers retry when showtimes fail', async () => {
    vi.mocked(listShowOptions).mockRejectedValue(new Error('offline'))
    renderPage()
    expect(await screen.findByRole('alert')).toHaveTextContent('Showtimes unavailable')
    expect(screen.getByRole('button', { name: 'Try again' })).toBeInTheDocument()
  })
})
