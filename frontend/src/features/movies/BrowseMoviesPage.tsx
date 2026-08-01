import { useQuery } from '@tanstack/react-query'
import {
  CalendarDays,
  Clock3,
  Filter,
  PlayCircle,
  RotateCcw,
  Search,
  Ticket,
  X,
} from 'lucide-react'
import { useEffect, useMemo, useState, type FormEvent } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { MovieCard } from '../../shared/ui/MovieCard'
import {
  formatDuration,
  formatTaxonomy,
  listMovies,
  type Movie,
  type MovieStatus,
} from './api'

const languages = ['English', 'Hindi', 'Spanish', 'French']
const genres = [
  { label: 'Action', value: 'ACTION' },
  { label: 'Sci-Fi', value: 'SCI_FI' },
  { label: 'Drama', value: 'DRAMA' },
  { label: 'Comedy', value: 'COMEDY' },
  { label: 'Horror', value: 'HORROR' },
]
const certificates = ['U', 'UA', 'PG_13', 'A']
const statuses: Array<{ label: string; value: MovieStatus | '' }> = [
  { label: 'All', value: '' },
  { label: 'Now showing', value: 'RUNNING' },
  { label: 'Coming soon', value: 'UPCOMING' },
  { label: 'Past releases', value: 'ENDED' },
]

type FilterPanelProps = {
  language: string
  genre: string
  certificate: string
  setFilter: (name: string, value: string) => void
  clear: () => void
}

function FilterPanel({
  language,
  genre,
  certificate,
  setFilter,
  clear,
}: FilterPanelProps) {
  return (
    <div>
      <div className="flex items-center justify-between">
        <h2 className="font-display text-lg font-bold">Filters</h2>
        <button className="focus-ring flex items-center gap-1 rounded text-xs font-semibold text-brand-soft" onClick={clear} type="button">
          <RotateCcw size={13} /> Clear
        </button>
      </div>

      <fieldset className="mt-8">
        <legend className="text-sm font-semibold">Language</legend>
        <div className="mt-4 flex flex-wrap gap-2">
          {languages.map((item) => (
            <button
              aria-pressed={language === item}
              className={`focus-ring rounded-full border px-3 py-1.5 text-xs transition ${language === item ? 'border-brand bg-brand/12 text-brand-soft' : 'border-white/10 text-muted hover:border-white/25'}`}
              key={item}
              onClick={() => setFilter('language', language === item ? '' : item)}
              type="button"
            >
              {item}
            </button>
          ))}
        </div>
      </fieldset>

      <fieldset className="mt-8">
        <legend className="text-sm font-semibold">Genre</legend>
        <div className="mt-4 space-y-3">
          {genres.map((item) => (
            <label className="flex cursor-pointer items-center gap-3 text-sm text-muted hover:text-ink" key={item.value}>
              <input
                checked={genre === item.value}
                className="h-4 w-4 accent-[#e50914]"
                name="genre"
                onChange={() => setFilter('genre', genre === item.value ? '' : item.value)}
                type="checkbox"
              />
              {item.label}
            </label>
          ))}
        </div>
      </fieldset>

      <fieldset className="mt-8">
        <legend className="text-sm font-semibold">Certificate</legend>
        <div className="mt-4 grid grid-cols-2 gap-2">
          {certificates.map((item) => (
            <button
              aria-pressed={certificate === item}
              className={`focus-ring rounded-lg border px-3 py-2 text-xs font-semibold ${certificate === item ? 'border-brand bg-brand/12 text-brand-soft' : 'border-white/10 text-muted'}`}
              key={item}
              onClick={() => setFilter('certificate', certificate === item ? '' : item)}
              type="button"
            >
              {item.replace('_', '-')}
            </button>
          ))}
        </div>
      </fieldset>
    </div>
  )
}

function FeaturedMovie({ movie }: { movie: Movie }) {
  return (
    <article className="poster-glow group relative min-h-[390px] overflow-hidden rounded-3xl border border-white/10 bg-surface-low">
      {movie.posterUrl && (
        <img alt="" className="absolute inset-0 h-full w-full object-cover object-[center_28%] opacity-50 transition duration-700 group-hover:scale-105" src={movie.posterUrl} />
      )}
      <div className="absolute inset-0 bg-gradient-to-r from-black via-black/75 to-black/15" />
      <div className="absolute inset-0 bg-gradient-to-t from-black via-transparent to-transparent" />
      <div className="relative flex min-h-[390px] max-w-2xl flex-col justify-end p-6 md:p-10">
        <div className="flex flex-wrap gap-2">
          <span className="rounded-md bg-brand px-3 py-1 text-[10px] font-bold tracking-wider text-white">
            {movie.status === 'UPCOMING' ? 'COMING SOON' : 'NOW SHOWING'}
          </span>
          <span className="glass-dark rounded-md px-3 py-1 text-[10px] font-bold tracking-wider">
            {movie.certificate?.replace('_', '-') || 'NOT RATED'}
          </span>
        </div>
        <h2 className="mt-4 text-balance font-display text-3xl font-black md:text-5xl">{movie.title}</h2>
        <p className="mt-4 line-clamp-2 max-w-xl text-sm leading-6 text-muted">{movie.description}</p>
        <p className="mt-4 flex flex-wrap items-center gap-4 text-xs text-muted">
          <span className="flex items-center gap-1.5"><Clock3 size={14} /> {formatDuration(movie.duration)}</span>
          <span>{formatTaxonomy(movie.genres)}</span>
          <span>{formatTaxonomy(movie.languages)}</span>
        </p>
        <div className="mt-7 flex flex-wrap gap-3">
          <Link className="focus-ring flex items-center gap-2 rounded-xl bg-brand px-5 py-3 text-sm font-bold" to={`/movies/${movie.id}`}>
            <Ticket size={17} /> Book now
          </Link>
          {movie.trailerUrl && (
            <a className="glass focus-ring flex items-center gap-2 rounded-xl px-5 py-3 text-sm font-semibold" href={movie.trailerUrl} rel="noreferrer" target="_blank">
              <PlayCircle size={17} /> Trailer
            </a>
          )}
        </div>
      </div>
    </article>
  )
}

function CatalogSkeleton() {
  return (
    <div aria-label="Loading movies" className="grid grid-cols-2 gap-5 md:grid-cols-3 xl:grid-cols-4">
      {[0, 1, 2, 3, 4, 5, 6, 7].map((item) => (
        <div className="animate-pulse" key={item}>
          <div className="aspect-[2/3] rounded-2xl bg-white/7" />
          <div className="mt-4 h-5 w-3/4 rounded bg-white/7" />
        </div>
      ))}
    </div>
  )
}

export function BrowseMoviesPage() {
  const [searchParams, setSearchParams] = useSearchParams()
  const search = searchParams.get('search') ?? ''
  const language = searchParams.get('language') ?? ''
  const genre = searchParams.get('genre') ?? ''
  const certificate = searchParams.get('certificate') ?? ''
  const rawStatus = searchParams.get('status')
  const status = statuses.some((item) => item.value === rawStatus) ? rawStatus as MovieStatus : undefined
  const [searchDraft, setSearchDraft] = useState(search)
  const [sort, setSort] = useState('release')
  const [visibleCount, setVisibleCount] = useState(8)
  const [filtersOpen, setFiltersOpen] = useState(false)

  useEffect(() => setSearchDraft(search), [search])
  useEffect(() => setVisibleCount(8), [certificate, genre, language, search, sort, status])

  const movies = useQuery({
    queryKey: ['movie-catalog', { genre, language, search, status }],
    queryFn: () => listMovies({
      genre: genre || undefined,
      language: language || undefined,
      status,
      title: search || undefined,
    }),
  })

  const filteredMovies = useMemo(() => {
    if (!movies.data) return []
    const result = movies.data.filter((movie) => {
      const languageMatch = !language || movie.languages.some((item) => item.name.toLowerCase() === language.toLowerCase())
      const genreMatch = !genre || movie.genres.some((item) => item.name.toLowerCase() === genre.toLowerCase())
      const statusMatch = !status || movie.status === status
      const certificateMatch = !certificate || movie.certificate === certificate
      return languageMatch && genreMatch && statusMatch && certificateMatch
    })

    return result.toSorted((a, b) => {
      if (sort === 'title') return a.title.localeCompare(b.title)
      if (sort === 'duration') return b.duration - a.duration
      return b.releaseDate.localeCompare(a.releaseDate)
    })
  }, [certificate, genre, language, movies.data, sort, status])

  function setFilter(name: string, value: string) {
    setSearchParams((current) => {
      const next = new URLSearchParams(current)
      if (value) next.set(name, value)
      else next.delete(name)
      return next
    })
  }

  function clearFilters() {
    setSearchParams((current) => {
      const next = new URLSearchParams()
      const currentSearch = current.get('search')
      if (currentSearch) next.set('search', currentSearch)
      return next
    })
  }

  function submitSearch(event: FormEvent) {
    event.preventDefault()
    setFilter('search', searchDraft.trim())
  }

  const filterPanelProps = { language, genre, certificate, setFilter, clear: clearFilters }
  const featured = filteredMovies[0]
  const activeFilterCount = [language, genre, certificate].filter(Boolean).length

  return (
    <main className="page-shell min-h-screen pb-24 pt-28">
      <div className="mb-8">
        <p className="text-xs font-bold tracking-[0.2em] text-brand-soft">NOW EXPLORING</p>
        <div className="mt-2 flex flex-col justify-between gap-5 lg:flex-row lg:items-end">
          <div>
            <h1 className="font-display text-4xl font-black tracking-tight md:text-5xl">Find your next movie</h1>
            <p className="mt-3 text-muted">From crowd favourites to your next hidden gem.</p>
          </div>
          <form className="relative w-full lg:max-w-md" onSubmit={submitSearch}>
            <label className="sr-only" htmlFor="catalog-search">Search movie titles</label>
            <Search className="absolute left-4 top-1/2 -translate-y-1/2 text-muted" size={18} />
            <input className="glass w-full rounded-full py-3.5 pl-11 pr-12 text-sm outline-none focus:border-brand-soft" id="catalog-search" onChange={(event) => setSearchDraft(event.target.value)} placeholder="Search movie titles…" value={searchDraft} />
            {searchDraft && (
              <button aria-label="Clear search" className="focus-ring absolute right-4 top-1/2 -translate-y-1/2 rounded text-muted hover:text-ink" onClick={() => { setSearchDraft(''); setFilter('search', '') }} type="button">
                <X size={17} />
              </button>
            )}
          </form>
        </div>
      </div>

      <div className="mb-8 flex gap-2 overflow-x-auto pb-2">
        {statuses.map((item) => (
          <button
            aria-pressed={(status ?? '') === item.value}
            className={`focus-ring shrink-0 rounded-full px-4 py-2 text-xs font-semibold transition ${(status ?? '') === item.value ? 'bg-brand text-white' : 'glass text-muted hover:text-ink'}`}
            key={item.label}
            onClick={() => setFilter('status', item.value)}
            type="button"
          >
            {item.label}
          </button>
        ))}
      </div>

      <div className="grid gap-8 lg:grid-cols-[240px_minmax(0,1fr)]">
        <aside className="glass sticky top-24 hidden h-fit rounded-2xl p-6 lg:block">
          <FilterPanel {...filterPanelProps} />
        </aside>

        <div className="min-w-0">
          {featured && <FeaturedMovie movie={featured} />}

          <div className={`${featured ? 'mt-12' : ''} mb-7 flex items-center justify-between gap-4`}>
            <div>
              <h2 className="font-display text-xl font-bold">Movies</h2>
              {!movies.isPending && <p className="mt-1 text-xs text-muted">{filteredMovies.length} {filteredMovies.length === 1 ? 'title' : 'titles'} found</p>}
            </div>
            <div className="flex items-center gap-3">
              <button className="glass focus-ring relative flex items-center gap-2 rounded-xl px-3 py-2 text-xs font-semibold lg:hidden" onClick={() => setFiltersOpen(true)} type="button">
                <Filter size={15} /> Filters
                {activeFilterCount > 0 && <span className="grid h-5 w-5 place-items-center rounded-full bg-brand text-[10px]">{activeFilterCount}</span>}
              </button>
              <label className="flex items-center gap-2 text-xs text-muted">
                <span className="hidden sm:inline">Sort:</span>
                <select className="rounded-lg border border-white/10 bg-surface-low px-3 py-2 text-ink outline-none focus:border-brand-soft" onChange={(event) => setSort(event.target.value)} value={sort}>
                  <option value="release">Newest</option>
                  <option value="title">Title</option>
                  <option value="duration">Duration</option>
                </select>
              </label>
            </div>
          </div>

          {movies.isPending && <CatalogSkeleton />}
          {movies.isError && (
            <div role="alert" className="glass rounded-2xl py-16 text-center">
              <CalendarDays className="mx-auto text-brand-soft" />
              <h2 className="mt-4 font-display text-lg font-bold">The listings are unavailable</h2>
              <p className="mt-2 text-sm text-muted">Please try the catalogue again in a moment.</p>
              <button className="focus-ring mt-5 rounded-lg bg-brand px-4 py-2 text-sm font-semibold" onClick={() => void movies.refetch()} type="button">Try again</button>
            </div>
          )}
          {movies.isSuccess && filteredMovies.length === 0 && (
            <div className="rounded-2xl border border-dashed border-white/15 py-16 text-center">
              <Search className="mx-auto text-muted" />
              <h2 className="mt-4 font-display text-lg font-bold">No matching movies</h2>
              <p className="mt-2 text-sm text-muted">Try another title or clear a filter.</p>
              <button className="focus-ring mt-5 text-sm font-semibold text-brand-soft" onClick={() => { setSearchParams({}); setSearchDraft('') }} type="button">Clear everything</button>
            </div>
          )}
          {movies.isSuccess && filteredMovies.length > 0 && (
            <>
              <div className="grid grid-cols-2 gap-x-4 gap-y-8 sm:grid-cols-3 xl:grid-cols-4">
                {filteredMovies.slice(0, visibleCount).map((movie) => <MovieCard fluid key={movie.id} movie={movie} />)}
              </div>
              {visibleCount < filteredMovies.length && (
                <div className="mt-12 text-center">
                  <button className="focus-ring rounded-full border border-brand-soft px-8 py-3 text-sm font-semibold text-brand-soft transition hover:bg-brand/10" onClick={() => setVisibleCount((count) => count + 8)} type="button">
                    Load more movies
                  </button>
                </div>
              )}
            </>
          )}
        </div>
      </div>

      {filtersOpen && (
        <div aria-modal="true" className="fixed inset-0 z-[60] bg-black/70 backdrop-blur-sm lg:hidden" role="dialog">
          <div className="absolute inset-x-0 bottom-0 max-h-[85vh] overflow-y-auto rounded-t-3xl border-t border-white/10 bg-surface p-6 pb-10">
            <button aria-label="Close filters" className="focus-ring absolute right-5 top-5 rounded-full p-2 text-muted" onClick={() => setFiltersOpen(false)} type="button"><X size={20} /></button>
            <FilterPanel {...filterPanelProps} />
            <button className="focus-ring mt-8 w-full rounded-xl bg-brand py-3 text-sm font-bold" onClick={() => setFiltersOpen(false)} type="button">Show {filteredMovies.length} movies</button>
          </div>
        </div>
      )}
    </main>
  )
}
