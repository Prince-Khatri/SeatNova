import { useMutation, useQuery } from '@tanstack/react-query'
import { AlertTriangle, ArrowLeft, Armchair, Clock3, MapPin } from 'lucide-react'
import { useMemo, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { ApiError } from '../../shared/api/client'
import { useAuth } from '../../shared/auth/AuthContext'
import { createBooking, getShowAvailability } from './api'

export function SeatSelectionPage() {
  const { showId = '' } = useParams()
  const navigate = useNavigate()
  const { userId } = useAuth()
  const [selectedIds, setSelectedIds] = useState<string[]>([])
  const availabilityQuery = useQuery({
    queryKey: ['show-availability', showId],
    queryFn: () => getShowAvailability(showId),
    enabled: Boolean(showId),
    staleTime: 5_000,
  })
  const seatsById = useMemo(
    () => new Map(availabilityQuery.data?.seats.map((seat) => [seat.id, seat]) ?? []),
    [availabilityQuery.data],
  )
  const totalAmount = selectedIds.reduce(
    (sum, seatId) => sum + (seatsById.get(seatId)?.price ?? 0),
    0,
  )
  const bookingMutation = useMutation({
    mutationFn: () => {
      if (!userId) throw new Error('Your account identifier is missing. Please sign in again.')
      return createBooking({ userId, showId, seatIds: selectedIds, totalAmount })
    },
    onSuccess: (booking) => navigate(`/bookings/${booking.id}`),
    onError: (error) => {
      if (error instanceof ApiError && (error.status === 409 || error.status === 422)) {
        setSelectedIds([])
        void availabilityQuery.refetch()
      }
    },
  })

  if (availabilityQuery.isPending) {
    return <main aria-label="Loading seats" className="page-shell min-h-[80vh] animate-pulse pb-24 pt-32"><div className="mx-auto h-96 max-w-4xl rounded-2xl bg-white/5" /></main>
  }

  if (availabilityQuery.isError) {
    return (
      <main className="page-shell grid min-h-[75vh] place-items-center pb-20 pt-28 text-center">
        <div role="alert">
          <Armchair className="mx-auto text-brand-soft" size={40} />
          <h1 className="mt-4 font-display text-3xl font-black">Seats unavailable</h1>
          <p className="mt-3 text-sm text-muted">This show may have ended or the latest seat map could not load.</p>
          <button className="focus-ring mt-6 rounded-xl bg-brand px-5 py-3 text-sm font-bold" onClick={() => void availabilityQuery.refetch()} type="button">Try again</button>
        </div>
      </main>
    )
  }

  const { show, screen, theatre, seats } = availabilityQuery.data
  const rows = seats.reduce<Map<string, typeof seats>>((result, seat) => {
    const row = result.get(seat.rowLabel) ?? []
    row.push(seat)
    result.set(seat.rowLabel, row)
    return result
  }, new Map())
  const expired = show.status !== 'ACTIVE' || new Date(show.startTime).getTime() <= Date.now()
  const conflict = bookingMutation.error instanceof ApiError
    && [409, 422].includes(bookingMutation.error.status)

  return (
    <main className="page-shell min-h-screen pb-36 pt-28">
      <Link className="focus-ring inline-flex items-center gap-2 rounded-lg text-sm text-muted hover:text-ink" to={`/movies/${show.movieId}/theatres`}>
        <ArrowLeft size={17} /> Change showtime
      </Link>
      <section className="mt-7 flex flex-col justify-between gap-4 border-b border-white/8 pb-7 md:flex-row md:items-end">
        <div>
          <p className="text-xs font-bold tracking-[0.18em] text-brand-soft">SELECT SEATS</p>
          <h1 className="mt-2 font-display text-3xl font-black">{theatre.name}</h1>
          <p className="mt-2 flex flex-wrap gap-x-5 gap-y-2 text-sm text-muted">
            <span className="flex items-center gap-1.5"><MapPin size={15} /> {theatre.city}</span>
            <span>{screen.name}</span>
            <span className="flex items-center gap-1.5"><Clock3 size={15} /> {new Date(show.startTime).toLocaleString('en-IN', { dateStyle: 'medium', timeStyle: 'short' })}</span>
          </p>
        </div>
        <div className="flex flex-wrap gap-4 text-xs text-muted">
          <span><i className="mr-2 inline-block h-3 w-3 rounded bg-surface-high ring-1 ring-white/20" />Available</span>
          <span><i className="mr-2 inline-block h-3 w-3 rounded bg-brand" />Selected</span>
          <span><i className="mr-2 inline-block h-3 w-3 rounded bg-white/10" />Unavailable</span>
        </div>
      </section>

      {expired ? (
        <div className="mt-12 rounded-2xl border border-brand/25 bg-brand/8 p-8 text-center" role="alert">
          <AlertTriangle className="mx-auto text-brand-soft" />
          <h2 className="mt-3 font-display text-2xl font-bold">This show is no longer available</h2>
          <Link className="focus-ring mt-5 inline-flex rounded-xl bg-brand px-5 py-3 text-sm font-bold" to={`/movies/${show.movieId}/theatres`}>Choose another show</Link>
        </div>
      ) : (
        <>
          <section aria-label={`${screen.name} seat map`} className="mx-auto mt-12 max-w-5xl overflow-x-auto pb-4">
            <div className="mx-auto mb-14 min-w-[600px] max-w-3xl">
              <div className="h-2 rounded-[100%] bg-gradient-to-r from-transparent via-brand-soft to-transparent shadow-[0_8px_24px_rgba(255,180,170,0.3)]" />
              <p className="mt-3 text-center text-[10px] font-bold tracking-[0.3em] text-muted">SCREEN</p>
            </div>
            <div className="min-w-[600px] space-y-3">
              {[...rows.entries()].map(([rowLabel, rowSeats]) => (
                <div className="flex items-center justify-center gap-2" key={rowLabel}>
                  <span className="w-7 text-center text-xs font-bold text-muted">{rowLabel}</span>
                  {rowSeats.sort((a, b) => a.seatNumber - b.seatNumber).map((seat) => {
                    const available = seat.status === 'AVAILABLE'
                    const selected = selectedIds.includes(seat.id)
                    return (
                      <button
                        aria-label={`Seat ${seat.rowLabel}${seat.seatNumber}, ${seat.seatType}, ₹${seat.price}${available ? '' : ', unavailable'}`}
                        aria-pressed={selected}
                        className={`focus-ring h-9 w-9 rounded-t-lg rounded-b-sm text-[10px] font-bold transition ${
                          selected
                            ? 'bg-brand text-white shadow-lg shadow-brand/25'
                            : available
                              ? 'bg-surface-high text-muted ring-1 ring-white/15 hover:bg-brand/30 hover:text-ink'
                              : 'cursor-not-allowed bg-white/8 text-white/25'
                        }`}
                        disabled={!available || bookingMutation.isPending}
                        key={seat.id}
                        onClick={() => setSelectedIds((current) => selected
                          ? current.filter((id) => id !== seat.id)
                          : [...current, seat.id])}
                        type="button"
                      >
                        {seat.seatNumber}
                      </button>
                    )
                  })}
                  <span className="w-7 text-center text-xs font-bold text-muted">{rowLabel}</span>
                </div>
              ))}
            </div>
          </section>

          {bookingMutation.isError && (
            <div className="mx-auto mt-8 max-w-2xl rounded-xl border border-brand/30 bg-brand/8 p-4 text-sm" role="alert">
              <strong>{conflict ? 'Those seats were just taken.' : 'Booking could not be started.'}</strong>
              <span className="ml-2 text-muted">{conflict ? 'The seat map has been refreshed—please choose again.' : bookingMutation.error.message}</span>
            </div>
          )}
        </>
      )}

      {!expired && (
        <div className="fixed inset-x-0 bottom-0 z-30 border-t border-white/10 bg-surface/95 px-4 py-4 backdrop-blur-xl md:bottom-0">
          <div className="page-shell flex items-center justify-between gap-4">
            <div>
              <p className="text-xs text-muted">{selectedIds.length ? `${selectedIds.length} seat${selectedIds.length === 1 ? '' : 's'} selected` : 'Select your seats'}</p>
              <p className="mt-1 font-display text-xl font-black">₹{totalAmount.toFixed(2)}</p>
            </div>
            <button
              className="focus-ring rounded-xl bg-brand px-6 py-3.5 text-sm font-bold disabled:cursor-not-allowed disabled:opacity-45"
              disabled={!selectedIds.length || bookingMutation.isPending || !userId}
              onClick={() => bookingMutation.mutate()}
              type="button"
            >
              {bookingMutation.isPending ? 'Holding seats…' : userId ? 'Hold seats & continue' : 'Account unavailable'}
            </button>
          </div>
        </div>
      )}
    </main>
  )
}
