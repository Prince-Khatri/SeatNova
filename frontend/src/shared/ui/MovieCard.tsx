import { CalendarDays, Clock3 } from 'lucide-react'
import { Link } from 'react-router-dom'
import { formatDuration, formatTaxonomy, type Movie } from '../../features/movies/api'

type MovieCardProps = {
  movie: Movie
  compact?: boolean
  fluid?: boolean
}

export function MovieCard({ movie, compact = false, fluid = false }: MovieCardProps) {
  const release = new Date(`${movie.releaseDate}T00:00:00`)

  return (
    <Link
      className={`focus-ring group block rounded-2xl ${compact || fluid ? '' : 'min-w-64 snap-start md:min-w-70'}`}
      to={`/movies/${movie.id}`}
    >
      <div className="poster-glow relative aspect-[2/3] overflow-hidden rounded-2xl border border-white/10 bg-[radial-gradient(circle_at_70%_20%,#6b1017,#1c1b1b_48%,#0a0a0a)] transition duration-500">
        {movie.posterUrl && (
          <img
            alt={`${movie.title} poster`}
            className="h-full w-full object-cover transition duration-700 group-hover:scale-105"
            onError={(event) => {
              event.currentTarget.style.display = 'none'
            }}
            src={movie.posterUrl}
          />
        )}
        <div className="absolute inset-x-0 bottom-0 bg-gradient-to-t from-black via-black/75 to-transparent p-4 pt-14 opacity-0 transition group-hover:opacity-100">
          <span className="glass-dark inline-flex rounded-md px-2 py-1 text-[10px] font-semibold tracking-widest">
            {movie.certificate || 'NR'}
          </span>
        </div>
      </div>
      <h3 className={`${compact ? 'mt-3 text-sm' : 'mt-4 text-lg'} truncate font-display font-semibold transition group-hover:text-brand-soft`}>
        {movie.title}
      </h3>
      <p className="mt-1 flex items-center gap-1.5 truncate text-xs text-muted">
        {compact ? (
          <>
            <CalendarDays size={12} />
            {release.toLocaleDateString('en-IN', { day: 'numeric', month: 'short' })}
          </>
        ) : (
          <>
            <Clock3 size={12} />
            {[formatTaxonomy(movie.genres), formatDuration(movie.duration)].filter(Boolean).join(' • ')}
          </>
        )}
      </p>
    </Link>
  )
}
