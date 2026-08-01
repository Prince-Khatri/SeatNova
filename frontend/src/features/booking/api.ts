import { apiRequest } from '../../shared/api/client'

export type ShowStatus = 'ACTIVE' | 'CANCELLED' | 'COMPLETE'
export type SeatStatus = 'AVAILABLE' | 'HELD' | 'BOOKED'

export type ShowSummary = {
  id: string
  movieId: string
  screenId: string
  startTime: string
  endTime: string
  language: string
  basePrice: number
  status: ShowStatus
}

export type ShowAvailability = {
  show: Omit<ShowSummary, 'screenId'>
  screen: { id: string; name: string; totalSeats: number }
  theatre: { id: string; name: string; city: string; address: string }
  seats: Array<{
    id: string
    rowLabel: string
    seatNumber: number
    seatType: string
    status: SeatStatus
    price: number
  }>
}

export type BookingStatus =
  | 'HOLD'
  | 'CONFIRMED'
  | 'CANCELLATION_PENDING'
  | 'CANCELLED'
  | 'EXPIRED'
  | 'REFUND_FAILED'

export type BookingPaymentStatus =
  | 'SUCCESSFUL'
  | 'PENDING'
  | 'FAILED'
  | 'ABORTED'
  | 'REFUND_PENDING'
  | 'REFUNDED'
  | 'REFUND_FAILED'

export type Booking = {
  id: string
  userId: string
  showId: string
  totalAmount: number
  bookingStatus: BookingStatus
  paymentStatus: BookingPaymentStatus
  expiresAt: string
  createdAt: string
  updatedAt: string
  seatIds: string[]
}

export type Payment = {
  message: string | null
  bookingId: string
  razorpayOrderId: string | null
  razorpayPaymentId: string | null
  amount: number
  currency: string
  status: 'CREATED' | 'PENDING' | 'SUCCESS' | 'FAILED' | 'REFUNDED'
  method: string | null
}

export function listShows(movieId: string) {
  return apiRequest<ShowSummary[]>(
    `/theatre-service/api/v1/shows/movie/${encodeURIComponent(movieId)}`,
  )
}

export function getShowAvailability(showId: string) {
  return apiRequest<ShowAvailability>(
    `/theatre-service/api/v1/shows/${encodeURIComponent(showId)}/availability`,
  )
}

export async function listShowOptions(movieId: string) {
  const shows = await listShows(movieId)
  return Promise.all(
    shows
      .filter((show) => show.status === 'ACTIVE')
      .map((show) => getShowAvailability(show.id)),
  )
}

export function createBooking(input: {
  userId: string
  showId: string
  seatIds: string[]
  totalAmount: number
}) {
  return apiRequest<Booking>('/booking-service/bookings', {
    method: 'POST',
    body: JSON.stringify(input),
  })
}

export function getBooking(bookingId: string) {
  return apiRequest<Booking>(
    `/booking-service/bookings/${encodeURIComponent(bookingId)}`,
  )
}

export function listUserBookings(userId: string) {
  return apiRequest<Booking[]>(
    `/booking-service/bookings/user/${encodeURIComponent(userId)}`,
  )
}

export function getPayment(bookingId: string) {
  return apiRequest<Payment>(
    `/payment-service/payments/${encodeURIComponent(bookingId)}`,
  )
}

export const terminalBookingStatuses: ReadonlySet<BookingStatus> = new Set([
  'CONFIRMED',
  'CANCELLED',
  'EXPIRED',
  'REFUND_FAILED',
])

export const terminalPaymentStatuses: ReadonlySet<Payment['status']> = new Set([
  'SUCCESS',
  'FAILED',
  'REFUNDED',
])
