import { useQuery } from '@tanstack/react-query'
import {
  ArrowLeft,
  CalendarDays,
  Check,
  Clock3,
  Film,
  Languages,
  PlayCircle,
  Share2,
  Ticket,
  Video,
} from 'lucide-react'
import { useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { formatDuration, formatTaxonomy, getMovie } from './api'

function DetailsSkeleton() {
  return (
    <main aria-label="Loading movie details" className="min-h-screen animate-pulse pt-18">
      <div className="h-[62vh] bg-white/5" />
      <div className="page-shell grid -translate-y-24 gap-8 lg:grid-cols-[300px_1fr]">
        <div className="aspect-[2/3] rounded-2xl bg-white/8" />
        <div className="pt-28">
          <div className="h-8 w-40 rounded bg-white/8" />
          <div className="mt-5 h-28 rounded bg-white/5" />
        </div>
      </div>
    </main>
  )
}

export function MovieDetailsPage() {
  const { movieId = '' } = useParams()
  const [saved, setSaved] = useState(false)
  const movieQuery = useQuery({
    queryKey: ['movie', movieId],
    queryFn: () => getMovie(movieId),
    enabled: Boolean(movieId),
  })

  if (movieQuery.isPending) return <DetailsSkeleton />

  if (movieQuery.isError) {
    return (
      <main className="page-shell grid min-h-[78vh] place-items-center pb-20 pt-28 text-center">
        <div role="alert">
          <Film className="mx-auto text-brand-soft" size={40} />
          <h1 className="mt-5 font-display text-3xl font-black">Movie not available</h1>
          <p className="mx-auto mt-3 max-w-md text-sm leading-6 text-muted">
            This title may have been removed, or the movie service is temporarily unavailable.
          </p>
          <div className="mt-7 flex justify-center gap-3">
            <button className="focus-ring rounded-xl bg-brand px-5 py-3 text-sm font-semibold" onClick={() => void movieQuery.refetch()} type="button">
              Try again
            </button>
            <Link className="glass focus-ring rounded-xl px-5 py-3 text-sm font-semibold" to="/movies">
              Browse movies
            </Link>
          </div>
        </div>
      </main>
    )
  }

  const movie = movieQuery.data
  const releaseDate = new Date(`${movie.releaseDate}T00:00:00`)
  const isRunning = movie.status === 'RUNNING'

  return (
    <main className="min-h-screen pb-24">
      <section className="relative min-h-[620px] overflow-hidden pt-18 md:h-[78vh]">
        {movie.posterUrl ? (
          <img
            alt=""
            className="absolute inset-0 h-full w-full object-cover object-[center_28%] opacity-45 blur-[1px]"
            src={movie.posterUrl}
          />
        ) : (
          <div className="absolute inset-0 bg-[radial-gradient(circle_at_70%_20%,#72131c,#251012_42%,#0a0a0a_75%)]" />
        )}
        <div className="absolute inset-0 bg-gradient-to-r from-canvas via-canvas/70 to-canvas/15" />
        <div className="absolute inset-0 bg-gradient-to-t from-canvas via-transparent to-canvas/35" />

        <div className="page-shell relative flex h-full min-h-[550px] flex-col justify-center py-20">
          <Link className="focus-ring absolute top-25 flex items-center gap-2 rounded-lg text-sm text-muted transition hover:text-ink" to="/movies">
            <ArrowLeft size={17} /> Back to movies
          </Link>
          {movie.trailerUrl && (
            <a
              aria-label={`Watch ${movie.title} trailer`}
              className="glass focus-ring grid h-18 w-18 place-items-center rounded-full transition hover:scale-105 hover:border-brand/50 md:h-22 md:w-22"
              href={movie.trailerUrl}
              rel="noreferrer"
              target="_blank"
            >
              <PlayCircle className="text-white" fill="rgb(255 255 255 / 0.15)" size={38} />
            </a>
          )}
          <div className="mt-7 flex flex-wrap items-center gap-2">
            <span className="rounded-md bg-brand px-3 py-1 text-[10px] font-bold tracking-[0.16em] text-white">
              {isRunning ? 'NOW SHOWING' : movie.status === 'UPCOMING' ? 'COMING SOON' : 'PAST RELEASE'}
            </span>
            <span className="glass-dark rounded-md px-3 py-1 text-[10px] font-bold tracking-wider">
              {movie.certificate?.replace('_', '-') || 'NOT RATED'}
            </span>
          </div>
          <h1 className="mt-5 max-w-4xl text-balance font-display text-4xl font-black uppercase leading-[1.05] tracking-[-0.04em] md:text-6xl">
            {movie.title}
          </h1>
          <p className="mt-5 flex flex-wrap items-center gap-x-5 gap-y-2 text-sm text-muted">
            <span>{formatTaxonomy(movie.genres) || 'Genre unavailable'}</span>
            <span className="flex items-center gap-1.5"><Clock3 size={14} /> {formatDuration(movie.duration)}</span>
            <span className="flex items-center gap-1.5"><CalendarDays size={14} /> {releaseDate.getFullYear()}</span>
          </p>
        </div>
      </section>

      <section className="page-shell relative z-10 -mt-28 grid gap-9 pb-18 lg:grid-cols-[310px_minmax(0,1fr)]">
        <div>
          <div className="aspect-[2/3] overflow-hidden rounded-2xl border border-white/10 bg-[radial-gradient(circle_at_70%_20%,#6b1017,#1c1b1b_48%,#0a0a0a)] shadow-2xl">
            {movie.posterUrl && (
              <img
                alt={`${movie.title} poster`}
                className="h-full w-full object-cover"
                onError={(event) => { event.currentTarget.style.display = 'none' }}
                src={movie.posterUrl}
              />
            )}
          </div>

          <div className="glass mt-5 rounded-2xl p-5">
            {[
              { icon: Clock3, label: 'Runtime', value: formatDuration(movie.duration) },
              {
                icon: CalendarDays,
                label: 'Release',
                value: releaseDate.toLocaleDateString('en-IN', { day: 'numeric', month: 'short', year: 'numeric' }),
              },
              { icon: Languages, label: 'Languages', value: formatTaxonomy(movie.languages) || 'Not specified' },
              { icon: Video, label: 'Certificate', value: movie.certificate?.replace('_', '-') || 'Not rated' },
            ].map(({ icon: Icon, label, value }) => (
              <div className="flex items-center gap-3 border-b border-white/7 py-4 first:pt-0 last:border-0 last:pb-0" key={label}>
                <Icon className="text-brand-soft" size={17} />
                <div className="min-w-0">
                  <p className="text-[10px] font-bold uppercase tracking-[0.15em] text-muted">{label}</p>
                  <p className="mt-1 truncate text-sm font-semibold">{value}</p>
                </div>
              </div>
            ))}
          </div>
        </div>

        <div className="pt-4 lg:pt-32">
          <p className="text-xs font-bold tracking-[0.2em] text-brand-soft">THE STORY</p>
          <h2 className="mt-3 font-display text-2xl font-bold">About the movie</h2>
          <p className="mt-5 max-w-3xl text-base leading-8 text-muted">
            {movie.description || 'A synopsis has not been provided for this movie yet.'}
          </p>

          <div className="mt-10 flex flex-wrap gap-2">
            {movie.genres.map((genre) => (
              <span className="glass rounded-full px-4 py-2 text-xs font-semibold text-muted" key={genre.id}>
                {formatTaxonomy([genre])}
              </span>
            ))}
            {movie.languages.map((language) => (
              <span className="rounded-full border border-brand/25 bg-brand/5 px-4 py-2 text-xs font-semibold text-brand-soft" key={language.id}>
                {formatTaxonomy([language])}
              </span>
            ))}
          </div>

          <div className="mt-10 flex flex-wrap gap-3 border-t border-white/8 pt-8">
            <button
              aria-pressed={saved}
              className="glass focus-ring flex items-center gap-2 rounded-xl px-5 py-3 text-sm font-semibold transition hover:bg-white/10"
              onClick={() => setSaved((current) => !current)}
              type="button"
            >
              {saved ? <Check className="text-brand-soft" size={17} /> : <Film size={17} />}
              {saved ? 'Saved to watchlist' : 'Add to watchlist'}
            </button>
            <button
              className="glass focus-ring flex items-center gap-2 rounded-xl px-5 py-3 text-sm font-semibold transition hover:bg-white/10"
              onClick={() => {
                if (navigator.share) void navigator.share({ title: movie.title, url: window.location.href })
                else void navigator.clipboard?.writeText(window.location.href)
              }}
              type="button"
            >
              <Share2 size={17} /> Share
            </button>
          </div>

          <div className="glass mt-12 rounded-2xl p-6 md:p-8">
            <p className="text-xs font-bold tracking-[0.16em] text-brand-soft">READY FOR THE BIG SCREEN?</p>
            <div className="mt-3 flex flex-col justify-between gap-5 md:flex-row md:items-center">
              <div>
                <h2 className="font-display text-xl font-bold">
                  {isRunning ? 'Choose a cinema and showtime' : 'Explore movies playing now'}
                </h2>
                <p className="mt-2 text-sm text-muted">
                  {isRunning ? 'The next step will show available theatres for this title.' : 'Booking is available for movies currently in theatres.'}
                </p>
              </div>
              <Link
                className="focus-ring flex shrink-0 items-center justify-center gap-2 rounded-xl bg-brand px-6 py-3.5 text-sm font-bold shadow-lg shadow-brand/20"
                to={isRunning ? `/movies/${movie.id}/theatres` : '/movies?status=RUNNING'}
              >
                <Ticket size={18} /> {isRunning ? 'Book tickets' : 'Browse now'}
              </Link>
            </div>
          </div>
        </div>
      </section>

      {isRunning && (
        <div className="pointer-events-none fixed inset-x-0 bottom-20 z-30 px-4 md:bottom-6">
          <div className="page-shell flex justify-end">
            <Link className="pointer-events-auto focus-ring flex items-center gap-2 rounded-full bg-brand px-7 py-4 font-display text-sm font-bold shadow-2xl shadow-brand/35 transition hover:-translate-y-1" to={`/movies/${movie.id}/theatres`}>
              Book tickets <Ticket size={18} />
            </Link>
          </div>
        </div>
      )}
    </main>
  )
}
