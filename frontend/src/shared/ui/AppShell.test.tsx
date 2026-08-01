import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { AppShell } from './AppShell'

vi.mock('../auth/AuthContext', () => ({
  useAuth: () => ({
    profile: { firstName: 'Asha' },
    logout: vi.fn(),
  }),
}))

describe('AppShell navigation', () => {
  it('marks the current route active and targets real home sections', () => {
    const { container } = render(
      <MemoryRouter initialEntries={['/movies/42']}>
        <AppShell>
          <main>Movie details</main>
        </AppShell>
      </MemoryRouter>,
    )

    const movieLinks = screen.getAllByRole('link', { name: 'Movies' })
    expect(
      movieLinks.filter((link) => link.classList.contains('text-brand-soft')),
    ).toHaveLength(2)
    expect(screen.getAllByRole('link', { name: 'Cinemas' })[0]).toHaveAttribute(
      'href',
      '/#cinemas',
    )
    expect(screen.getByRole('link', { name: 'Search movies' })).toHaveAttribute(
      'href',
      '/#discover',
    )
    expect(container.querySelector('a[href="#"]')).not.toBeInTheDocument()
  })
})
