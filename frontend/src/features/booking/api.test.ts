import { apiRequest } from '../../shared/api/client'
import {
  createBooking,
  getBooking,
  getPayment,
  getShowAvailability,
  listShowOptions,
  listShows,
  listUserBookings,
  type ShowSummary,
} from './api'

vi.mock('../../shared/api/client', () => ({ apiRequest: vi.fn() }))

const activeShow: ShowSummary = {
  id: 'show-1',
  movieId: 'movie-1',
  screenId: 'screen-1',
  startTime: '2026-08-02T18:00:00',
  endTime: '2026-08-02T20:30:00',
  language: 'Hindi',
  basePrice: 250,
  status: 'ACTIVE',
}

describe('booking API', () => {
  it('uses the gateway theatre routes and enriches active shows', async () => {
    vi.mocked(apiRequest)
      .mockResolvedValueOnce([activeShow, { ...activeShow, id: 'show-2', status: 'CANCELLED' }])
      .mockResolvedValueOnce({ show: activeShow })

    await expect(listShowOptions('movie/id')).resolves.toEqual([{ show: activeShow }])
    expect(apiRequest).toHaveBeenNthCalledWith(
      1,
      '/theatre-service/api/v1/shows/movie/movie%2Fid',
    )
    expect(apiRequest).toHaveBeenNthCalledWith(
      2,
      '/theatre-service/api/v1/shows/show-1/availability',
    )
  })

  it('maps each public API operation to its finalized gateway route', async () => {
    vi.mocked(apiRequest).mockResolvedValue(undefined)

    await listShows('movie-1')
    await getShowAvailability('show-1')
    await createBooking({
      userId: 'user-1',
      showId: 'show-1',
      seatIds: ['seat-1'],
      totalAmount: 325,
    })
    await getBooking('booking-1')
    await listUserBookings('user-1')
    await getPayment('booking-1')

    expect(apiRequest).toHaveBeenCalledWith('/theatre-service/api/v1/shows/movie/movie-1')
    expect(apiRequest).toHaveBeenCalledWith('/theatre-service/api/v1/shows/show-1/availability')
    expect(apiRequest).toHaveBeenCalledWith('/booking-service/bookings', {
      method: 'POST',
      body: JSON.stringify({
        userId: 'user-1',
        showId: 'show-1',
        seatIds: ['seat-1'],
        totalAmount: 325,
      }),
    })
    expect(apiRequest).toHaveBeenCalledWith('/booking-service/bookings/booking-1')
    expect(apiRequest).toHaveBeenCalledWith('/booking-service/bookings/user/user-1')
    expect(apiRequest).toHaveBeenCalledWith('/payment-service/payments/booking-1')
  })
})
