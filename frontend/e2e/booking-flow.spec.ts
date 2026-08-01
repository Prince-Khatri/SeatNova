import { expect, test, type Page } from '@playwright/test'

const showId = process.env.E2E_SHOW_ID
const username = process.env.E2E_USERNAME
const password = process.env.E2E_PASSWORD

async function signIn(page: Page) {
  await page.goto(`/shows/${showId}/seats`)
  if (page.url().includes('/realms/seatnova/')) {
    await page.getByLabel(/username or email/i).fill(username!)
    await page.getByLabel(/password/i).fill(password!)
    await page.getByRole('button', { name: /sign in/i }).click()
  }
  await expect(page.getByText('SELECT SEATS')).toBeVisible()
}

test.describe.serial('booking through gateway and mock payment', () => {
  test.skip(!showId || !username || !password,
    'Set E2E_SHOW_ID, E2E_USERNAME, and E2E_PASSWORD for the live-stack tests')

  let bookedSeatNumber: string

  test('holds an available seat and reaches booking confirmation', async ({ page }) => {
    await signIn(page)

    const availableSeat = page.getByRole('button', {
      name: /^Seat .*, .*₹\d+(?:\.\d+)?$/,
    }).first()
    await expect(availableSeat).toBeEnabled()
    bookedSeatNumber = (await availableSeat.textContent())!.trim()
    await availableSeat.click()
    await page.getByRole('button', { name: 'Hold seats & continue' }).click()

    await expect(page).toHaveURL(/\/bookings\/[0-9a-f-]+$/)
    await expect(page.getByRole('heading', { name: 'Your seats are confirmed' }))
      .toBeVisible({ timeout: 20_000 })
    await expect(page.getByText('CONFIRMED', { exact: true })).toBeVisible()
    await expect(page.getByText('SUCCESS', { exact: true })).toBeVisible()
  })

  test('shows the confirmed seat as unavailable to another session', async ({ browser }) => {
    const context = await browser.newContext()
    const page = await context.newPage()
    await signIn(page)

    const bookedSeat = page.getByRole('button', {
      name: new RegExp(`Seat [A-Z]+${bookedSeatNumber}, .*unavailable$`),
    })
    await expect(bookedSeat).toBeDisabled()
    await context.close()
  })

  test('renders a recoverable error for a missing show through the gateway', async ({ page }) => {
    await signIn(page)
    await page.goto('/shows/00000000-0000-0000-0000-000000000000/seats')

    await expect(page.getByRole('heading', { name: 'Seats unavailable' })).toBeVisible()
    await expect(page.getByRole('button', { name: 'Try again' })).toBeVisible()
  })
})
