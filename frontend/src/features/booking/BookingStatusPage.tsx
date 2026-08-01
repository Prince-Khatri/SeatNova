import { useQuery } from '@tanstack/react-query'
import { AlertTriangle, CheckCircle2, Clock3, RefreshCw, Ticket, XCircle } from 'lucide-react'
import { useEffect, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import {
  getBooking,
  getPayment,
  terminalBookingStatuses,
  terminalPaymentStatuses,
} from './api'

function useCountdown(expiresAt?: string) {
  const [now, setNow] = useState(() => Date.now())
  useEffect(() => {
    const interval = window.setInterval(() => setNow(Date.now()), 1_000)
    return () => window.clearInterval(interval)
  }, [])
  return Math.max(0, Math.ceil(
    ((expiresAt ? new Date(expiresAt).getTime() : 0) - now) / 1000,
  ))
}

export function BookingStatusPage() {
  const { bookingId = '' } = useParams()
  const bookingQuery = useQuery({
    queryKey: ['booking', bookingId],
    queryFn: () => getBooking(bookingId),
    enabled: Boolean(bookingId),
    staleTime: 0,
    refetchInterval: ({ state }) => {
      const booking = state.data
      return booking && terminalBookingStatuses.has(booking.bookingStatus) ? false : 2_000
    },
  })
  const paymentQuery = useQuery({
    queryKey: ['payment', bookingId],
    queryFn: () => getPayment(bookingId),
    enabled: Boolean(bookingQuery.data),
    retry: true,
    staleTime: 0,
    refetchInterval: ({ state }) => {
      const payment = state.data
      const bookingFailed = bookingQuery.data
        && ['CANCELLED', 'EXPIRED', 'REFUND_FAILED'].includes(bookingQuery.data.bookingStatus)
      return (payment && terminalPaymentStatuses.has(payment.status)) || bookingFailed ? false : 2_000
    },
  })
  const seconds = useCountdown(bookingQuery.data?.expiresAt)

  if (bookingQuery.isPending) {
    return <main aria-label="Loading booking" className="page-shell grid min-h-[75vh] place-items-center pb-20 pt-28"><RefreshCw className="animate-spin text-brand-soft" size={38} /></main>
  }

  if (bookingQuery.isError) {
    return (
      <main className="page-shell grid min-h-[75vh] place-items-center pb-20 pt-28 text-center">
        <div role="alert">
          <Ticket className="mx-auto text-brand-soft" size={40} />
          <h1 className="mt-4 font-display text-3xl font-black">Booking not available</h1>
          <p className="mt-3 text-sm text-muted">We could not retrieve this booking.</p>
          <button className="focus-ring mt-6 rounded-xl bg-brand px-5 py-3 text-sm font-bold" onClick={() => void bookingQuery.refetch()} type="button">Try again</button>
        </div>
      </main>
    )
  }

  const booking = bookingQuery.data
  const payment = paymentQuery.data
  const paymentSuccessful = payment?.status === 'SUCCESS'
    || booking.paymentStatus === 'SUCCESSFUL'
  const confirmed = booking.bookingStatus === 'CONFIRMED'
  const failed = ['CANCELLED', 'EXPIRED', 'REFUND_FAILED'].includes(booking.bookingStatus)
    || payment?.status === 'FAILED'
    || ['FAILED', 'ABORTED', 'REFUND_FAILED'].includes(booking.paymentStatus)
  const expired = booking.bookingStatus === 'EXPIRED' || (!confirmed && seconds === 0)
  const pending = !confirmed && !failed && !expired

  return (
    <main className="page-shell min-h-[78vh] pb-24 pt-32">
      <section className="mx-auto max-w-2xl text-center">
        {confirmed ? <CheckCircle2 className="mx-auto text-emerald-400" size={54} />
          : failed || expired ? <XCircle className="mx-auto text-brand-soft" size={54} />
            : <RefreshCw className="mx-auto animate-spin text-brand-soft" size={48} />}
        <p className="mt-5 text-xs font-bold tracking-[0.2em] text-brand-soft">BOOKING STATUS</p>
        <h1 className="mt-3 font-display text-3xl font-black md:text-4xl">
          {confirmed
            ? 'Your seats are confirmed'
            : expired
              ? 'Your seat hold expired'
              : failed
                ? 'Booking was not completed'
                : paymentSuccessful
                  ? 'Payment received—confirming seats'
                  : 'Seats held—confirming payment'}
        </h1>
        <p className="mx-auto mt-4 max-w-lg text-sm leading-6 text-muted">
          {confirmed
            ? 'Your booking is ready. Keep this reference handy when you arrive.'
            : expired
              ? 'The selected seats have been released. Choose a showtime to try again.'
              : failed
                ? 'No further action will be taken. You can safely choose another show.'
                : paymentSuccessful
                  ? 'Payment succeeded. We are waiting for the booking service to confirm your seats.'
                  : 'We are checking the booking and payment services automatically.'}
        </p>

        {pending && (
          <div className="mx-auto mt-7 inline-flex items-center gap-2 rounded-full border border-brand/25 bg-brand/8 px-5 py-2.5 font-display text-sm font-bold" role="timer">
            <Clock3 size={17} /> Hold expires in {Math.floor(seconds / 60)}:{String(seconds % 60).padStart(2, '0')}
          </div>
        )}

        <dl className="glass mt-9 grid gap-px overflow-hidden rounded-2xl text-left sm:grid-cols-2">
          {[
            ['Reference', booking.id],
            ['Seats', `${booking.seatIds.length} selected`],
            ['Total', `₹${Number(booking.totalAmount).toFixed(2)}`],
            ['Booking', booking.bookingStatus.replaceAll('_', ' ')],
            ['Payment', payment?.status ?? booking.paymentStatus.replaceAll('_', ' ')],
            ['Created', new Date(booking.createdAt).toLocaleString('en-IN', { dateStyle: 'medium', timeStyle: 'short' })],
          ].map(([label, value]) => (
            <div className="border-b border-white/7 p-5 sm:border-r" key={label}>
              <dt className="text-[10px] font-bold uppercase tracking-[0.16em] text-muted">{label}</dt>
              <dd className={`mt-2 break-words text-sm font-semibold ${label === 'Reference' ? 'font-mono text-xs' : ''}`}>{value}</dd>
            </div>
          ))}
        </dl>

        {paymentQuery.isError && pending && (
          <p className="mt-5 flex items-center justify-center gap-2 text-xs text-muted" role="status">
            <AlertTriangle size={14} /> Payment details are still being initialized; checking again.
          </p>
        )}
        <div className="mt-8 flex flex-wrap justify-center gap-3">
          {(failed || expired) && <Link className="focus-ring rounded-xl bg-brand px-5 py-3 text-sm font-bold" to="/movies">Choose another movie</Link>}
          <Link className="glass focus-ring rounded-xl px-5 py-3 text-sm font-semibold" to="/bookings">View my bookings</Link>
        </div>
      </section>
    </main>
  )
}
