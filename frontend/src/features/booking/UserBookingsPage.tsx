import { useQuery } from '@tanstack/react-query'
import { CalendarDays, ChevronRight, Ticket } from 'lucide-react'
import { Link } from 'react-router-dom'
import { useAuth } from '../../shared/auth/AuthContext'
import { listUserBookings } from './api'

export function UserBookingsPage() {
  const { userId } = useAuth()
  const bookingsQuery = useQuery({
    queryKey: ['user-bookings', userId],
    queryFn: () => listUserBookings(userId as string),
    enabled: Boolean(userId),
    staleTime: 10_000,
  })

  if (!userId) {
    return (
      <main className="page-shell grid min-h-[75vh] place-items-center pb-20 pt-28 text-center">
        <div role="alert">
          <Ticket className="mx-auto text-brand-soft" size={40} />
          <h1 className="mt-4 font-display text-3xl font-black">Account unavailable</h1>
          <p className="mt-3 text-sm text-muted">Your sign-in token does not contain a user identifier. Please sign out and sign in again.</p>
        </div>
      </main>
    )
  }

  if (bookingsQuery.isPending) {
    return <main aria-label="Loading bookings" className="page-shell min-h-[75vh] animate-pulse pb-20 pt-32"><div className="h-12 w-64 rounded bg-white/8" /><div className="mt-10 h-52 rounded-2xl bg-white/5" /></main>
  }

  if (bookingsQuery.isError) {
    return (
      <main className="page-shell grid min-h-[75vh] place-items-center pb-20 pt-28 text-center">
        <div role="alert">
          <Ticket className="mx-auto text-brand-soft" size={40} />
          <h1 className="mt-4 font-display text-3xl font-black">Bookings unavailable</h1>
          <p className="mt-3 text-sm text-muted">Your booking history could not be loaded.</p>
          <button className="focus-ring mt-6 rounded-xl bg-brand px-5 py-3 text-sm font-bold" onClick={() => void bookingsQuery.refetch()} type="button">Try again</button>
        </div>
      </main>
    )
  }

  const bookings = [...bookingsQuery.data].sort((a, b) => b.createdAt.localeCompare(a.createdAt))

  return (
    <main className="page-shell min-h-[78vh] pb-24 pt-32">
      <p className="text-xs font-bold tracking-[0.2em] text-brand-soft">YOUR TICKETS</p>
      <h1 className="mt-3 font-display text-4xl font-black">My bookings</h1>
      <p className="mt-3 text-sm text-muted">Track active holds, payment results, and past bookings.</p>

      {bookings.length === 0 ? (
        <section className="py-24 text-center">
          <CalendarDays className="mx-auto text-brand-soft" size={40} />
          <h2 className="mt-4 font-display text-2xl font-bold">No bookings yet</h2>
          <p className="mt-2 text-sm text-muted">Your first cinema night is only a few clicks away.</p>
          <Link className="focus-ring mt-6 inline-flex rounded-xl bg-brand px-5 py-3 text-sm font-bold" to="/movies">Browse movies</Link>
        </section>
      ) : (
        <section aria-label="Booking history" className="mt-9 space-y-4">
          {bookings.map((booking) => (
            <Link className="glass focus-ring flex flex-col justify-between gap-5 rounded-2xl p-6 transition hover:border-brand/30 sm:flex-row sm:items-center" key={booking.id} to={`/bookings/${booking.id}`}>
              <div>
                <div className="flex flex-wrap items-center gap-3">
                  <h2 className="font-display text-lg font-bold">{booking.seatIds.length} seat{booking.seatIds.length === 1 ? '' : 's'}</h2>
                  <span className={`rounded-full px-3 py-1 text-[10px] font-bold tracking-wider ${
                    booking.bookingStatus === 'CONFIRMED'
                      ? 'bg-emerald-400/12 text-emerald-300'
                      : ['CANCELLED', 'EXPIRED', 'REFUND_FAILED'].includes(booking.bookingStatus)
                        ? 'bg-brand/12 text-brand-soft'
                        : 'bg-amber-300/10 text-amber-200'
                  }`}>{booking.bookingStatus.replaceAll('_', ' ')}</span>
                </div>
                <p className="mt-2 font-mono text-xs text-muted">{booking.id}</p>
                <p className="mt-3 text-xs text-muted">{new Date(booking.createdAt).toLocaleString('en-IN', { dateStyle: 'medium', timeStyle: 'short' })}</p>
              </div>
              <div className="flex items-center justify-between gap-6 sm:justify-end">
                <div className="text-right">
                  <p className="font-display text-xl font-black">₹{Number(booking.totalAmount).toFixed(2)}</p>
                  <p className="mt-1 text-[10px] uppercase tracking-wider text-muted">{booking.paymentStatus.replaceAll('_', ' ')}</p>
                </div>
                <ChevronRight className="text-brand-soft" size={22} />
              </div>
            </Link>
          ))}
        </section>
      )}
    </main>
  )
}
