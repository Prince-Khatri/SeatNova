import { LogOut, MapPin, Search, Ticket, UserRound } from 'lucide-react'
import { Link, NavLink } from 'react-router-dom'
import type { PropsWithChildren } from 'react'
import { useAuth } from '../auth/AuthContext'

const desktopNavClass = ({ isActive }: { isActive: boolean }) =>
  `focus-ring border-b-2 py-2 text-sm font-semibold transition ${
    isActive
      ? 'border-brand text-brand-soft'
      : 'border-transparent text-muted hover:text-brand-soft'
  }`

const mobileNavClass = ({ isActive }: { isActive: boolean }) =>
  `focus-ring rounded-xl px-4 py-2 text-xs font-semibold transition ${
    isActive ? 'bg-brand/15 text-brand-soft' : 'text-muted hover:text-brand-soft'
  }`

function Brand() {
  return (
    <NavLink className="focus-ring flex items-center gap-2 rounded-lg" to="/">
      <span className="grid h-9 w-9 rotate-[-8deg] place-items-center rounded-lg bg-brand text-white shadow-lg shadow-brand/25">
        <Ticket size={21} />
      </span>
      <span className="font-display text-xl font-black tracking-[-0.06em] text-brand">
        SeatNova
      </span>
    </NavLink>
  )
}

export function AppShell({ children }: PropsWithChildren) {
  const { profile, logout } = useAuth()
  const displayName = profile?.firstName ?? profile?.username ?? 'Moviegoer'

  return (
    <div className="min-h-screen bg-canvas text-ink">
      <header className="fixed inset-x-0 top-0 z-50 border-b border-white/10 bg-surface/85 backdrop-blur-xl">
        <nav className="page-shell flex h-18 items-center justify-between">
          <div className="flex items-center gap-10">
            <Brand />
            <div className="hidden items-center gap-7 md:flex">
              <NavLink className={desktopNavClass} to="/movies">
                Movies
              </NavLink>
              {['Cinemas', 'Offers'].map((label) => (
                <Link className="focus-ring border-b-2 border-transparent py-2 text-sm font-medium text-muted transition hover:text-brand-soft" to={`/#${label.toLowerCase()}`} key={label}>
                  {label}
                </Link>
              ))}
            </div>
          </div>
          <div className="flex items-center gap-3 md:gap-5">
            <button className="glass focus-ring hidden items-center gap-2 rounded-full px-4 py-2 text-sm text-muted lg:flex" type="button">
              <MapPin size={16} />
              New Delhi
            </button>
            <Link aria-label="Search movies" className="focus-ring rounded-full p-2 text-ink transition hover:text-brand-soft" to="/#discover">
              <Search size={20} />
            </Link>
            <div className="group relative">
              <button aria-label={`${displayName} account menu`} className="focus-ring grid h-10 w-10 place-items-center rounded-full border border-brand/40 bg-brand/10 text-brand-soft" type="button">
                <UserRound size={20} />
              </button>
              <div className="glass invisible absolute right-0 top-12 w-48 translate-y-1 rounded-xl p-2 opacity-0 transition group-focus-within:visible group-focus-within:translate-y-0 group-focus-within:opacity-100 group-hover:visible group-hover:translate-y-0 group-hover:opacity-100">
                <p className="truncate px-3 py-2 text-xs text-muted">Signed in as {displayName}</p>
                <Link className="focus-ring flex w-full items-center gap-2 rounded-lg px-3 py-2 text-left text-sm hover:bg-white/10" to="/bookings">
                  <Ticket size={15} /> My bookings
                </Link>
                <button className="focus-ring flex w-full items-center gap-2 rounded-lg px-3 py-2 text-left text-sm hover:bg-white/10" onClick={() => void logout()} type="button">
                  <LogOut size={15} /> Sign out
                </button>
              </div>
            </div>
          </div>
        </nav>
      </header>

      {children}

      <footer className="border-t border-white/10 bg-[#0e0e0e] pb-24 pt-14 md:pb-8">
        <div className="page-shell grid gap-10 md:grid-cols-4">
          <div>
            <Brand />
            <p className="mt-5 max-w-sm text-sm leading-6 text-muted">
              Your seamless gateway to unforgettable stories on the silver screen.
            </p>
          </div>
          {[
            {
              title: 'Experience',
              links: [
                ['Movies', '/movies'],
                ['Cinemas', '/#cinemas'],
                ['Offers', '/#offers'],
              ],
            },
            {
              title: 'SeatNova',
              links: [
                ['Home', '/'],
                ['Discover', '/#discover'],
              ],
            },
          ].map(({ title, links }) => (
            <div className="flex flex-col gap-3" key={title}>
              <h2 className="font-display text-sm font-bold">{title}</h2>
              {links.map(([label, to]) => <Link className="text-sm text-muted hover:text-brand-soft" to={to} key={label}>{label}</Link>)}
            </div>
          ))}
          <div>
            <h2 className="font-display text-sm font-bold">Stay in the loop</h2>
            <p className="mt-3 text-sm text-muted">New releases and exclusive offers, no spoilers.</p>
            <form className="mt-4 flex gap-2" onSubmit={(event) => event.preventDefault()}>
              <label className="sr-only" htmlFor="newsletter">Email address</label>
              <input className="min-w-0 flex-1 rounded-lg border border-white/10 bg-surface-low px-3 py-2 text-sm outline-none focus:border-brand-soft" id="newsletter" placeholder="Email address" type="email" />
              <button aria-label="Subscribe" className="focus-ring rounded-lg bg-brand px-3" type="submit"><Ticket size={17} /></button>
            </form>
          </div>
        </div>
        <p className="page-shell mt-12 border-t border-white/5 pt-6 text-xs text-muted">© 2026 SeatNova. Crafted for the big screen.</p>
      </footer>

      <nav aria-label="Mobile navigation" className="glass fixed inset-x-3 bottom-3 z-40 flex justify-around rounded-2xl p-2 md:hidden">
        <NavLink className={mobileNavClass} end to="/">Home</NavLink>
        <NavLink className={mobileNavClass} to="/movies">Movies</NavLink>
        <NavLink className={mobileNavClass} to="/bookings">Bookings</NavLink>
      </nav>
    </div>
  )
}
