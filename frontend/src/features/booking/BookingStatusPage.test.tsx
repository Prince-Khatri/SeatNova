import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { getBooking, getPayment, type Booking } from './api'
import { BookingStatusPage } from './BookingStatusPage'

vi.mock('./api', async (importOriginal) => {
  const actual = await importOriginal<typeof import('./api')>()
  return { ...actual, getBooking: vi.fn(), getPayment: vi.fn() }
})

const booking: Booking = {
  id: 'booking-1',
  userId: 'user-1',
  showId: 'show-1',
  totalAmount: 500,
  bookingStatus: 'CONFIRMED',
  paymentStatus: 'SUCCESSFUL',
  expiresAt: '2099-08-02T18:10:00',
  createdAt: '2026-08-01T12:00:00',
  updatedAt: '2026-08-01T12:01:00',
  seatIds: ['seat-1', 'seat-2'],
}

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={['/bookings/booking-1']}>
        <Routes>
          <Route element={<BookingStatusPage />} path="/bookings/:bookingId" />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

describe('BookingStatusPage', () => {
  it('renders a terminal confirmed booking and payment', async () => {
    vi.mocked(getBooking).mockResolvedValue(booking)
    vi.mocked(getPayment).mockResolvedValue({
      bookingId: 'booking-1',
      status: 'SUCCESS',
      amount: 500,
      currency: 'INR',
    } as never)
    renderPage()

    expect(await screen.findByRole('heading', { name: 'Your seats are confirmed' })).toBeInTheDocument()
    expect(screen.getByText('₹500.00')).toBeInTheDocument()
    expect(await screen.findByText('SUCCESS')).toBeInTheDocument()
    expect(screen.queryByRole('timer')).not.toBeInTheDocument()
  })

  it('does not report confirmed seats while a successful payment is still being processed', async () => {
    vi.mocked(getBooking).mockResolvedValue({
      ...booking,
      bookingStatus: 'HOLD',
      paymentStatus: 'PENDING',
    })
    vi.mocked(getPayment).mockResolvedValue({
      bookingId: 'booking-1',
      status: 'SUCCESS',
      amount: 500,
      currency: 'INR',
    } as never)
    renderPage()

    expect(await screen.findByRole('heading', { name: 'Payment received—confirming seats' })).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Your seats are confirmed' })).not.toBeInTheDocument()
    expect(screen.getByRole('timer')).toBeInTheDocument()
  })

  it('offers recovery when the booking lookup fails', async () => {
    vi.mocked(getBooking).mockRejectedValue(new Error('offline'))
    renderPage()
    expect(await screen.findByRole('alert')).toHaveTextContent('Booking not available')
    expect(screen.getByRole('button', { name: 'Try again' })).toBeInTheDocument()
  })
})
