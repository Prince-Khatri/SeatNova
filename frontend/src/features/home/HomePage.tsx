import { useQuery } from '@tanstack/react-query'
import {
  ArrowRight,
  CalendarDays,
  ChevronRight,
  Clapperboard,
  CreditCard,
  MapPin,
  PlayCircle,
  Popcorn,
  Search,
  SlidersHorizontal,
  Star,
  Ticket,
} from 'lucide-react'
import { useState, type FormEvent } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { getMovies, type MovieStatus } from '../movies/api'
import { MovieCard } from '../../shared/ui/MovieCard'
import { cinemas, offers } from './fixtures'

function MovieRow({ status, title }: { status: MovieStatus; title: string }) {
  const movies = useQuery({
    queryKey: ['movies', status],
    queryFn: () => getMovies(status),
  })

  if (movies.isPending) {
    return (
      <div aria-label={`Loading ${title}`} className="flex gap-6 overflow-hidden">
        {[0, 1, 2, 3].map((item) => (
          <div className="min-w-64 animate-pulse md:min-w-70" key={item}>
            <div className="aspect-[2/3] rounded-2xl bg-white/7" />
            <div className="mt-4 h-5 w-3/4 rounded bg-white/7" />
          </div>
        ))}
      </div>
    )
  }

  if (movies.isError) {
    return (
      <div role="alert" className="glass rounded-2xl px-6 py-10 text-center">
        <Clapperboard className="mx-auto text-brand-soft" />
        <p className="mt-3 font-display font-semibold">The projector needs a moment.</p>
        <p className="mt-1 text-sm text-muted">We could not load {title.toLowerCase()}.</p>
        <button className="focus-ring mt-5 rounded-lg bg-brand px-4 py-2 text-sm font-semibold" onClick={() => void movies.refetch()} type="button">
          Try again
        </button>
      </div>
    )
  }

  if (!movies.data.length) {
    return (
      <div className="rounded-2xl border border-dashed border-white/15 px-6 py-10 text-center text-sm text-muted">
        No {title.toLowerCase()} are listed yet.
      </div>
    )
  }

  return (
    <div className="hide-scrollbar flex snap-x gap-6 overflow-x-auto pb-7">
      {movies.data.map((movie) => <MovieCard key={movie.id} movie={movie} />)}
    </div>
  )
}

function Hero() {
  const running = useQuery({
    queryKey: ['movies', 'RUNNING'],
    queryFn: () => getMovies('RUNNING'),
  })
  const featured = running.data?.[0]

  return (
    <section className="relative min-h-[680px] overflow-hidden pt-18 md:h-[90vh]">
      {featured?.posterUrl ? (
        <img alt="" className="absolute inset-0 h-full w-full object-cover object-center opacity-50 blur-[1px] md:object-[center_30%]" src={featured.posterUrl} />
      ) : (
        <div className="absolute inset-0 bg-[radial-gradient(circle_at_70%_25%,#71121b_0%,#2d1114_30%,#0a0a0a_72%)]" />
      )}
      <div className="absolute inset-0 bg-gradient-to-r from-canvas via-canvas/78 to-canvas/15" />
      <div className="absolute inset-0 bg-gradient-to-t from-canvas via-transparent to-canvas/30" />
      <div className="page-shell relative flex h-full min-h-[610px] items-center py-24">
        <div className="max-w-2xl">
          <div className="animate-rise flex items-center gap-3">
            <span className="glass-dark rounded-full px-3 py-1 text-[11px] font-semibold tracking-[0.18em] text-brand-soft">NOW SCREENING</span>
            <span className="flex items-center gap-1 text-sm text-brand-soft"><Star fill="currentColor" size={14} /> Audience favourite</span>
          </div>
          <h1 className="animate-rise mt-6 text-balance font-display text-4xl font-black uppercase leading-[1.05] tracking-[-0.04em] md:text-6xl" style={{ animationDelay: '100ms' }}>
            {featured?.title ?? 'Your next great story starts here'}
          </h1>
          <p className="animate-rise mt-5 max-w-xl text-base leading-7 text-muted md:text-lg" style={{ animationDelay: '180ms' }}>
            {featured?.description ?? 'Discover films, find your perfect seats, and make movie night effortless with SeatNova.'}
          </p>
          <div className="animate-rise mt-9 flex flex-wrap gap-3" style={{ animationDelay: '260ms' }}>
            <Link className="focus-ring flex items-center gap-2 rounded-xl bg-brand px-6 py-3.5 font-display text-sm font-bold shadow-xl shadow-brand/20 transition hover:-translate-y-0.5" to={featured ? `/movies/${featured.id}` : '/movies'}>
              <Ticket size={18} /> Book now
            </Link>
            {featured?.trailerUrl && (
              <a className="glass focus-ring flex items-center gap-2 rounded-xl px-6 py-3.5 font-display text-sm font-semibold transition hover:bg-white/10" href={featured.trailerUrl} rel="noreferrer" target="_blank">
                <PlayCircle size={18} /> Watch trailer
              </a>
            )}
          </div>
        </div>
      </div>
    </section>
  )
}

export function HomePage() {
  const navigate = useNavigate()
  const [search, setSearch] = useState('')
  const upcoming = useQuery({
    queryKey: ['movies', 'UPCOMING'],
    queryFn: () => getMovies('UPCOMING'),
  })

  function submitSearch(event: FormEvent) {
    event.preventDefault()
    const query = search.trim()
    navigate(query ? `/movies?search=${encodeURIComponent(query)}` : '/movies')
  }

  return (
    <main className="overflow-x-hidden">
      <Hero />

      <section className="page-shell relative z-10 -mt-20" id="discover">
        <form className="glass flex flex-col gap-3 rounded-2xl p-4 shadow-2xl shadow-black/40 md:flex-row md:p-5" onSubmit={submitSearch}>
          <label className="relative flex-1">
            <span className="sr-only">Search movies</span>
            <Search className="absolute left-4 top-1/2 -translate-y-1/2 text-muted" size={19} />
            <input className="w-full rounded-xl border border-white/5 bg-surface-low py-4 pl-12 pr-4 text-sm outline-none transition placeholder:text-muted/65 focus:border-brand-soft/60 focus:ring-2 focus:ring-brand/20" onChange={(event) => setSearch(event.target.value)} placeholder="Search for a movie…" value={search} />
          </label>
          <Link className="glass focus-ring flex items-center justify-center gap-2 rounded-xl px-5 py-3 text-sm font-semibold hover:bg-white/10" to="/movies">
            <CalendarDays size={17} /> Select date
          </Link>
          <Link className="glass focus-ring flex items-center justify-center gap-2 rounded-xl px-5 py-3 text-sm font-semibold hover:bg-white/10" to="/movies">
            <SlidersHorizontal size={17} /> Filters
          </Link>
        </form>
      </section>

      <section className="page-shell py-22">
        <div className="mb-9 flex items-end justify-between">
          <div>
            <p className="text-xs font-semibold tracking-[0.2em] text-brand-soft">CURATED FOR YOU</p>
            <h2 className="mt-2 font-display text-2xl font-bold md:text-3xl">Trending movies</h2>
            <p className="mt-2 text-sm text-muted">The stories everyone is talking about.</p>
          </div>
          <Link className="focus-ring hidden items-center gap-1 rounded text-sm font-semibold text-brand-soft sm:flex" to="/movies">View all <ArrowRight size={16} /></Link>
        </div>
        <MovieRow status="RUNNING" title="Trending movies" />
      </section>

      <section className="page-shell pb-16" id="offers">
        <div className="grid gap-6 md:grid-cols-2">
          {offers.map((offer, index) => (
            <article className="glass group relative overflow-hidden rounded-3xl p-7 transition hover:border-brand/35 md:p-9" key={offer.title}>
              {index === 0 ? <CreditCard className="text-brand-soft" size={32} /> : <Popcorn className="text-brand-soft" size={32} />}
              <p className="mt-6 text-[10px] font-bold tracking-[0.2em] text-brand-soft">{offer.eyebrow}</p>
              <h2 className="mt-2 font-display text-xl font-bold">{offer.title}</h2>
              <p className="mt-3 max-w-md text-sm leading-6 text-muted">{offer.description}</p>
              <button className="focus-ring mt-6 flex items-center gap-1 rounded text-sm font-semibold text-brand-soft" type="button">{offer.action} <ChevronRight size={16} /></button>
              <span className="absolute -bottom-10 -right-6 font-display text-[150px] font-black text-white/[0.025] transition group-hover:-rotate-6">{index === 0 ? '%' : '+'}</span>
            </article>
          ))}
        </div>
      </section>

      <section className="page-shell py-18" id="cinemas">
        <div>
          <p className="text-xs font-semibold tracking-[0.2em] text-brand-soft">NEAR YOU</p>
          <h2 className="mt-2 font-display text-2xl font-bold md:text-3xl">Popular cinemas</h2>
          <p className="mt-2 text-sm text-muted">Premium screens for a picture-perfect night.</p>
        </div>
        <div className="mt-9 grid gap-5 sm:grid-cols-2 lg:grid-cols-4">
          {cinemas.map((cinema) => (
            <article className="glass group rounded-2xl p-3 transition hover:-translate-y-1 hover:border-brand/30" key={cinema.name}>
              <div className="aspect-video overflow-hidden rounded-xl bg-surface-low">
                <img alt="" className="h-full w-full object-cover transition duration-700 group-hover:scale-105" loading="lazy" src={cinema.imageUrl} />
              </div>
              <div className="p-2 pt-4">
                <h3 className="font-display text-sm font-semibold">{cinema.name}</h3>
                <p className="mt-2 flex items-start gap-1 text-xs leading-5 text-muted"><MapPin className="mt-0.5 shrink-0" size={12} /> {cinema.location}</p>
                <div className="mt-3 flex flex-wrap gap-2">{cinema.tags.map((tag) => <span className="rounded-full border border-white/10 px-2 py-1 text-[9px] uppercase tracking-wider text-muted" key={tag}>{tag}</span>)}</div>
              </div>
            </article>
          ))}
        </div>
      </section>

      <section className="mt-14 bg-surface/60 py-20">
        <div className="page-shell">
          <p className="text-xs font-semibold tracking-[0.2em] text-brand-soft">COMING SOON</p>
          <h2 className="mt-2 font-display text-2xl font-bold md:text-3xl">Upcoming releases</h2>
          <p className="mt-2 text-sm text-muted">Save the date for your next escape.</p>
          {upcoming.isPending && <div className="mt-9 h-72 animate-pulse rounded-2xl bg-white/5" />}
          {upcoming.isError && <p role="alert" className="mt-9 rounded-xl border border-white/10 p-6 text-sm text-muted">Upcoming releases are unavailable right now.</p>}
          {upcoming.data && (
            upcoming.data.length ? (
              <div className="mt-9 grid grid-cols-2 gap-5 sm:grid-cols-3 lg:grid-cols-6">
                {upcoming.data.slice(0, 6).map((movie) => <MovieCard compact key={movie.id} movie={movie} />)}
              </div>
            ) : <p className="mt-9 text-sm text-muted">No upcoming releases have been announced.</p>
          )}
        </div>
      </section>
    </main>
  )
}
