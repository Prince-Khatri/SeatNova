import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { Link, MemoryRouter, Route, Routes } from 'react-router-dom'
import { ScrollToHash } from './ScrollToHash'

describe('ScrollToHash', () => {
  it('scrolls to a home section after navigating from another route', async () => {
    const scrollIntoView = vi.fn()
    HTMLElement.prototype.scrollIntoView = scrollIntoView
    vi.spyOn(window, 'scrollTo').mockImplementation(() => undefined)
    vi.spyOn(window, 'requestAnimationFrame').mockImplementation((callback) => {
      callback(0)
      return 1
    })
    const user = userEvent.setup()

    render(
      <MemoryRouter initialEntries={['/movies']}>
        <ScrollToHash />
        <Routes>
          <Route element={<Link to="/#cinemas">Find cinemas</Link>} path="/movies" />
          <Route element={<section id="cinemas">Cinema list</section>} path="/" />
        </Routes>
      </MemoryRouter>,
    )

    await user.click(screen.getByRole('link', { name: 'Find cinemas' }))

    expect(screen.getByText('Cinema list')).toBeInTheDocument()
    expect(scrollIntoView).toHaveBeenCalledWith({
      behavior: 'smooth',
      block: 'start',
    })
  })
})
