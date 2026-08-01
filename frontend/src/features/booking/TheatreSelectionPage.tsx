import { useQuery } from '@tanstack/react-query'
import { ArrowLeft, CalendarDays, Clock3, Film, MapPin, Ticket } from 'lucide-react'
import { Link, useParams } from 'react-router-dom'
import { getMovie } from '../movies/api'
import { listShowOptions, type ShowAvailability } from './api'

function formatShowTime(value: string) {
  return new Date(value).toLocaleTimeString('en-IN', {
    hour: 'numeric',
    minute: '2-digit',
  })
}

function formatShowDate(value: string) {
  return new Date(value).toLocaleDateString('en-IN', {
    weekday: 'short',
    day: 'numeric',
    month: 'short',
  })
}

function groupByTheatre(options: ShowAvailability[]) {
  return options.reduce<Map<string, ShowAvailability[]>>((groups, option) => {
    const current = groups.get(option.theatre.id) ?? []
    current.push(option)
    groups.set(option.theatre.id, current)
    return groups
  }, new Map())
}

export function TheatreSelectionPage() {
  const { movieId = '' } = useParams()
  const movieQuery = useQuery({
    queryKey: ['movie', movieId],
    queryFn: () => getMovie(movieId),
    enabled: Boolean(movieId),
  })
  const showsQuery = useQuery({
    queryKey: ['show-options', movieId],
    queryFn: () => listShowOptions(movieId),
    enabled: Boolean(movieId),
    staleTime: 15_000,
  })

  if (movieQuery.isPending || showsQuery.isPending) {
    return (
      <main aria-label="Loading theatres" className="page-shell min-h-[75vh] animate-pulse pb-20 pt-32">
        <div className="h-10 w-72 rounded bg-white/8" />
        <div className="mt-10 space-y-5">
          {[1, 2].map((item) => <div className="h-52 rounded-2xl bg-white/5" key={item} />)}
        </div>
      </main>
    )
  }

  if (movieQuery.isError || showsQuery.isError) {
    return (
      <main className="page-shell grid min-h-[75vh] place-items-center pb-20 pt-28 text-center">
        <div role="alert">
          <Film className="mx-auto text-brand-soft" size={40} />
          <h1 className="mt-4 font-display text-3xl font-black">Showtimes unavailable</h1>
          <p className="mt-3 text-sm text-muted">We could not load theatres for this movie.</p>
          <button className="focus-ring mt-6 rounded-xl bg-brand px-5 py-3 text-sm font-bold" onClick={() => {
            void movieQuery.refetch()
            void showsQuery.refetch()
          }} type="button">Try again</button>
        </div>
      </main>
    )
  }

  const groups = groupByTheatre(showsQuery.data)

  return (
    <main className="page-shell min-h-screen pb-24 pt-28">
      <Link className="focus-ring inline-flex items-center gap-2 rounded-lg text-sm text-muted hover:text-ink" to={`/movies/${movieId}`}>
        <ArrowLeft size={17} /> Movie details
      </Link>
      <div className="mt-8 border-b border-white/8 pb-8">
        <p className="text-xs font-bold tracking-[0.2em] text-brand-soft">CHOOSE YOUR SHOW</p>
        <h1 className="mt-3 font-display text-3xl font-black md:text-5xl">{movieQuery.data.title}</h1>
        <p className="mt-3 text-sm text-muted">{showsQuery.data.length} active showtime{showsQuery.data.length === 1 ? '' : 's'}</p>
      </div>

      {groups.size === 0 ? (
        <section className="py-24 text-center">
          <CalendarDays className="mx-auto text-brand-soft" size={38} />
          <h2 className="mt-4 font-display text-2xl font-bold">No active shows yet</h2>
          <p className="mt-2 text-sm text-muted">Check back soon or choose another movie.</p>
          <Link className="glass focus-ring mt-6 inline-flex rounded-xl px-5 py-3 text-sm font-semibold" to="/movies">Browse movies</Link>
        </section>
      ) : (
        <section aria-label="Available theatres" className="mt-8 space-y-6">
          {[...groups.values()].map((shows) => {
            const { theatre } = shows[0]
            return (
              <article className="glass rounded-2xl p-6 transition hover:border-brand/30 md:p-8" key={theatre.id}>
                <div className="grid gap-7 md:grid-cols-[minmax(220px,0.7fr)_1.3fr]">
                  <div>
                    <div className="grid h-28 place-items-center rounded-xl bg-[radial-gradient(circle_at_top,#5c1117,#191919_65%)]">
                      <Ticket className="text-brand-soft" size={35} />
                    </div>
                    <h2 className="mt-5 font-display text-xl font-bold">{theatre.name}</h2>
                    <p className="mt-2 flex items-start gap-2 text-sm leading-6 text-muted">
                      <MapPin className="mt-0.5 shrink-0 text-brand-soft" size={16} />
                      {theatre.address}, {theatre.city}
                    </p>
                  </div>
                  <div className="flex flex-col justify-center">
                    <p className="text-xs font-bold uppercase tracking-[0.16em] text-muted">Available showtimes</p>
                    <div className="mt-4 flex flex-wrap gap-3">
                      {shows.sort((a, b) => a.show.startTime.localeCompare(b.show.startTime)).map(({ show, screen, seats }) => {
                        const available = seats.filter((seat) => seat.status === 'AVAILABLE').length
                        return (
                          <Link
                            aria-label={`${formatShowTime(show.startTime)}, ${screen.name}, ${available} seats available`}
                            className="focus-ring rounded-xl border border-white/10 bg-surface-high px-4 py-3 transition hover:border-brand hover:text-brand-soft"
                            key={show.id}
                            to={`/shows/${show.id}/seats`}
                          >
                            <span className="flex items-center gap-2 font-bold"><Clock3 size={15} /> {formatShowTime(show.startTime)}</span>
                            <span className="mt-1 block text-[11px] text-muted">{formatShowDate(show.startTime)} · {screen.name} · {show.language}</span>
                            <span className="mt-1 block text-[11px] text-muted">{available} seats · from ₹{show.basePrice}</span>
                          </Link>
                        )
                      })}
                    </div>
                  </div>
                </div>
              </article>
            )
          })}
        </section>
      )}
    </main>
  )
}
