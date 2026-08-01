import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { useEffect } from 'react'
import { BrowserRouter, Link, Route, Routes } from 'react-router-dom'
import { BookingStatusPage } from './features/booking/BookingStatusPage'
import { SeatSelectionPage } from './features/booking/SeatSelectionPage'
import { TheatreSelectionPage } from './features/booking/TheatreSelectionPage'
import { UserBookingsPage } from './features/booking/UserBookingsPage'
import { HomePage } from './features/home/HomePage'
import { BrowseMoviesPage } from './features/movies/BrowseMoviesPage'
import { MovieDetailsPage } from './features/movies/MovieDetailsPage'
import { configureApiAuth } from './shared/api/client'
import { AuthProvider, useAuth } from './shared/auth/AuthContext'
import { AppShell } from './shared/ui/AppShell'
import { ScrollToHash } from './shared/ui/ScrollToHash'

const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      staleTime: 60_000,
      retry: 1,
    },
  },
})

function ApiAuthBridge() {
  const { getAccessToken } = useAuth()
  useEffect(() => configureApiAuth(getAccessToken), [getAccessToken])
  return null
}

function ComingSoon({ title }: { title: string }) {
  return (
    <main className="page-shell grid min-h-[75vh] place-items-center pb-20 pt-32 text-center">
      <div>
        <p className="text-xs font-bold tracking-[0.2em] text-brand-soft">NEXT FEATURE MODULE</p>
        <h1 className="mt-4 font-display text-4xl font-black">{title}</h1>
        <p className="mx-auto mt-3 max-w-md text-muted">This route is ready for its page-by-page implementation.</p>
        <Link className="focus-ring mt-7 inline-flex rounded-xl bg-brand px-5 py-3 text-sm font-semibold" to="/">Return home</Link>
      </div>
    </main>
  )
}

export default function App() {
  return (
    <QueryClientProvider client={queryClient}>
      <AuthProvider>
        <ApiAuthBridge />
        {/* Temporary local testing bypass. Restore RequireAuth before deployment. */}
        <BrowserRouter>
          <ScrollToHash />
          <AppShell>
            <Routes>
              <Route element={<HomePage />} path="/" />
              <Route element={<BrowseMoviesPage />} path="/movies" />
              <Route element={<MovieDetailsPage />} path="/movies/:movieId" />
              <Route element={<TheatreSelectionPage />} path="/movies/:movieId/theatres" />
              <Route element={<SeatSelectionPage />} path="/shows/:showId/seats" />
              <Route element={<BookingStatusPage />} path="/bookings/:bookingId" />
              <Route element={<UserBookingsPage />} path="/bookings" />
              <Route element={<ComingSoon title="Page not found" />} path="*" />
            </Routes>
          </AppShell>
        </BrowserRouter>
      </AuthProvider>
    </QueryClientProvider>
  )
}
