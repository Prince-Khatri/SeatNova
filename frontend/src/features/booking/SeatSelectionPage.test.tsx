import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { ApiError } from '../../shared/api/client'
import { createBooking, getShowAvailability, type ShowAvailability } from './api'
import { SeatSelectionPage } from './SeatSelectionPage'

vi.mock('../../shared/auth/AuthContext', () => ({
  useAuth: () => ({ userId: 'user-1' }),
}))
vi.mock('./api', async (importOriginal) => {
  const actual = await importOriginal<typeof import('./api')>()
  return { ...actual, createBooking: vi.fn(), getShowAvailability: vi.fn() }
})

const availability: ShowAvailability = {
  show: {
    id: 'show-1',
    movieId: 'movie-1',
    startTime: '2099-08-02T18:00:00',
    endTime: '2099-08-02T20:30:00',
    language: 'English',
    basePrice: 250,
    status: 'ACTIVE',
  },
  theatre: { id: 'theatre-1', name: 'Nova Cinema', city: 'Delhi', address: 'MG Road' },
  screen: { id: 'screen-1', name: 'Screen 1', totalSeats: 2 },
  seats: [
    { id: 'seat-1', rowLabel: 'A', seatNumber: 1, seatType: 'STANDARD', status: 'AVAILABLE', price: 250 },
    { id: 'seat-2', rowLabel: 'A', seatNumber: 2, seatType: 'PREMIUM', status: 'BOOKED', price: 400 },
  ],
}

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={['/shows/show-1/seats']}>
        <Routes>
          <Route element={<SeatSelectionPage />} path="/shows/:showId/seats" />
          <Route element={<p>Booking result</p>} path="/bookings/:bookingId" />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

describe('SeatSelectionPage', () => {
  beforeEach(() => vi.mocked(getShowAvailability).mockResolvedValue(availability))

  it('selects available seats, totals them, and submits once', async () => {
    vi.mocked(createBooking).mockResolvedValue({ id: 'booking-1' } as never)
    const user = userEvent.setup()
    renderPage()

    const seat = await screen.findByRole('button', { name: /seat a1/i })
    expect(screen.getByRole('button', { name: /seat a2/i })).toBeDisabled()
    await user.click(seat)
    expect(screen.getByText('₹250.00')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Hold seats & continue' }))

    await waitFor(() => expect(createBooking).toHaveBeenCalledTimes(1))
    expect(createBooking).toHaveBeenCalledWith({
      userId: 'user-1',
      showId: 'show-1',
      seatIds: ['seat-1'],
      totalAmount: 250,
    })
    expect(await screen.findByText('Booking result')).toBeInTheDocument()
  })

  it('clears stale selection and explains a booking conflict', async () => {
    vi.mocked(createBooking).mockRejectedValue(new ApiError('seat held', 409))
    const user = userEvent.setup()
    renderPage()

    await user.click(await screen.findByRole('button', { name: /seat a1/i }))
    await user.click(screen.getByRole('button', { name: 'Hold seats & continue' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Those seats were just taken')
    expect(screen.getByText('Select your seats')).toBeInTheDocument()
  })
})
