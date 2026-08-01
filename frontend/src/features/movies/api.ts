import { apiRequest } from '../../shared/api/client'

export type MovieStatus = 'UPCOMING' | 'RUNNING' | 'ENDED'

export type MovieTaxonomy = {
  id: number
  name: string
}

export type Movie = {
  id: string
  title: string
  description: string
  duration: number
  releaseDate: string
  certificate: string
  posterUrl: string | null
  trailerUrl: string | null
  status: MovieStatus
  genres: MovieTaxonomy[]
  languages: MovieTaxonomy[]
}

export type MovieFilters = {
  status?: MovieStatus
  language?: string
  genre?: string
  title?: string
}

export function listMovies(filters: MovieFilters = {}) {
  const { title, ...catalogFilters } = filters
  const params = new URLSearchParams()

  if (title) {
    params.set('title', title)
    return apiRequest<Movie[]>(`/movie-service/movies/search?${params}`)
  }

  Object.entries(catalogFilters).forEach(([key, value]) => {
    if (value) params.set(key, value)
  })
  const query = params.size ? `?${params}` : ''
  return apiRequest<Movie[]>(`/movie-service/movies${query}`)
}

export function getMovies(status: MovieStatus) {
  return listMovies({ status })
}

export function getMovie(movieId: string) {
  return apiRequest<Movie>(`/movie-service/movies/${encodeURIComponent(movieId)}`)
}

export function formatDuration(minutes: number) {
  const hours = Math.floor(minutes / 60)
  const remainder = minutes % 60
  return hours ? `${hours}h ${remainder ? `${remainder}m` : ''}`.trim() : `${minutes}m`
}

export function formatTaxonomy(items: MovieTaxonomy[]) {
  return items
    .map(({ name }) =>
      name
        .toLowerCase()
        .split('_')
        .map((word) => word.charAt(0).toUpperCase() + word.slice(1))
        .join(' '),
    )
    .join(', ')
}
