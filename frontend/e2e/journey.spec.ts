import { expect, test, type Browser, type Page } from '@playwright/test'
import { join } from 'node:path'

const photo = join(import.meta.dirname, 'photo.jpg')
// Away from the demo issues, and somewhere new each time, so that nothing counts as a duplicate.
const place = { latitude: 17.2 + Math.random() / 20, longitude: 78.3 + Math.random() / 20, accuracy: 8 }

async function person(browser: Browser, phone: boolean): Promise<Page> {
  const context = await browser.newContext({
    viewport: phone ? { width: 360, height: 780 } : { width: 1280, height: 800 },
    permissions: ['geolocation'], geolocation: place,
  })
  const page = await context.newPage()
  page.on('pageerror', (error) => { throw error })
  return page
}

async function fillSignIn(page: Page, role: string) {
  await page.getByLabel('Email').fill(`${role}@civicfix.demo`)
  await page.getByLabel('Password').fill(process.env.DEMO_PASSWORD!)
  await page.getByRole('button', { name: 'Sign in' }).click()
}

async function signIn(page: Page, role: string) {
  await page.goto('/login')
  await fillSignIn(page, role)
  await expect(page.getByRole('heading', { name: /^Hello/ })).toBeVisible()
}

const button = (page: Page, name: string) => page.getByRole('button', { name, exact: true })

async function repair(admin: Page, worker: Page, issue: string) {
  await admin.goto(`/admin/issues/${issue}`)
  // The option also says how many tasks the worker has.
  const option = admin.getByLabel('Worker').locator('option', { hasText: 'Demo Worker' })
  await admin.getByLabel('Worker').selectOption(await option.getAttribute('value'))
  await button(admin, 'Assign').last().click()
  await expect(admin.getByText('The worker was assigned.')).toBeVisible()

  await worker.goto(`/tasks/${issue}`)
  await button(worker, 'Start work').click()
  await worker.getByTestId('photo-input').setInputFiles(photo)
  await button(worker, 'Mark as repaired').click()
  await expect(worker.getByRole('heading', { name: 'My tasks' })).toBeVisible()
}

test('a problem is reported, repaired, disputed, repaired again and confirmed', async ({ browser }) => {
  const [citizen, admin, worker, visitor] = await Promise.all([true, false, true, false].map((phone) => person(browser, phone)))
  let issue = ''

  await test.step('a new citizen reports it in four steps', async () => {
    await citizen.goto('/register')
    await citizen.getByLabel('Full name').fill('Browser Test')
    await citizen.getByLabel('Email').fill(`browser-${Date.now()}@example.com`)
    await citizen.getByLabel('Password').fill('correct horse battery')
    await button(citizen, 'Create account').click()
    await expect(citizen.getByRole('heading', { name: 'You have not reported anything yet' })).toBeVisible()

    await citizen.goto('/report')
    await citizen.getByText('Pothole or damaged road').click()
    await citizen.getByLabel('Describe it').fill('Deep pothole in front of the school gate.')
    await button(citizen, 'Continue').click()
    await citizen.getByTestId('photo-input').setInputFiles(photo)
    await expect(citizen.getByRole('img', { name: 'Photo 1' })).toBeVisible()

    // The draft survives a reload, photo included.
    await citizen.reload()
    await expect(citizen.getByRole('img', { name: 'Photo 1' })).toBeVisible()
    await button(citizen, 'Continue').click()
    await button(citizen, 'Use my location').click()
    await expect(citizen.getByText(/within about 8 m/)).toBeVisible()
    await button(citizen, 'Continue').click()
    await button(citizen, 'Send report').click()
    await expect(citizen.getByText('Your report was sent.')).toBeVisible()

    const link = citizen.getByRole('link', { name: /Pothole or damaged road/ })
    issue = (await link.getAttribute('href'))!.split('/').pop()!
  })

  await test.step('an admin reviews it, and a worker repairs it', async () => {
    await Promise.all([signIn(admin, 'admin'), signIn(worker, 'worker')])
    await admin.goto(`/admin/issues/${issue}`)
    await admin.getByLabel('How serious is it?').selectOption('3')
    await button(admin, 'Accept for review').click()
    await expect(admin.getByText('The review was saved.')).toBeVisible()
    await repair(admin, worker, issue)
  })

  await test.step('the citizen disputes the repair with a photo', async () => {
    await citizen.goto(`/issues/${issue}`)
    await button(citizen, 'No, it is not').click()
    await citizen.getByTestId('photo-input').setInputFiles(photo)
    await citizen.getByLabel('What is still wrong? (optional)').fill('The hole is only half filled.')
    await button(citizen, 'Send and reopen').click()
    await expect(citizen.getByText('Thank you. The issue is open again.')).toBeVisible()
  })

  await test.step('it is repaired again, and this time confirmed', async () => {
    await repair(admin, worker, issue)
    await citizen.goto(`/issues/${issue}`)
    await button(citizen, 'Yes, it is fixed').click()
    await expect(citizen.getByText('Closed, verified').first()).toBeVisible()
  })

  await test.step('everyone can see how it ended, but not who reported it', async () => {
    await visitor.goto(`/issues/${issue}`)
    await expect(visitor.getByText('Closed, verified').first()).toBeVisible()
    await expect(visitor.getByText('Deep pothole in front of the school gate.')).toHaveCount(0)
    await expect(visitor.getByText('Browser Test')).toHaveCount(0)
  })
})

test('people only see the pages of their role', async ({ browser }) => {
  const page = await person(browser, false)
  await page.goto('/admin')
  await expect(page.getByRole('heading', { name: 'Sign in' })).toBeVisible()
  await fillSignIn(page, 'citizen')
  // Signing in leads back to the page that was asked for.
  await expect(page.getByRole('heading', { name: 'This page is for admins' })).toBeVisible()
  await page.goto('/nothing-here')
  await expect(page.getByRole('heading', { name: 'Page not found' })).toBeVisible()
})

test('a super admin changes the setup, moves an issue, and shuts out an account', async ({ browser }) => {
  const [boss, leaver] = await Promise.all([person(browser, false), person(browser, true)])
  const stamp = Date.now()
  await signIn(boss, 'super')

  await test.step('a new department and category can be used at once', async () => {
    await boss.goto('/admin/setup')
    await button(boss, 'Add a department').click()
    await boss.getByLabel('Name of the department').fill(`Parks ${stamp}`)
    await button(boss, 'Save').click()
    await expect(button(boss, `Edit Parks ${stamp}`)).toBeVisible()

    await button(boss, 'Add a category').click()
    await boss.getByLabel('Name of the category').fill(`Broken bench ${stamp}`)
    await boss.getByLabel('Department').selectOption(`Parks ${stamp}`)
    await boss.getByLabel('Hours to repair it').fill('72')
    await boss.getByLabel('Same problem within (metres)').fill('20')
    await button(boss, 'Save').click()
    await expect(button(boss, `Edit Broken bench ${stamp}`)).toBeVisible()
    await boss.goto('/report')
    await expect(boss.getByText(`Broken bench ${stamp}`)).toBeVisible()
  })

  await test.step('an issue moves there, with the reason in its history', async () => {
    await boss.goto('/admin')
    await boss.getByRole('link', { name: /#\d+$/ }).first().click()
    await boss.getByRole('link', { name: 'Open as a page' }).click()
    const move = boss.locator('form', { hasText: 'Move to another department' }).or(
      boss.locator('details', { hasText: 'Move to another department' })).last()
    await boss.getByText('Move to another department').click()
    await move.getByLabel('Department').selectOption(`Parks ${stamp}`)
    await move.getByLabel('Why?').fill('This is inside the park.')
    await button(boss, 'Move').click()
    await expect(boss.getByText('The issue was moved.')).toBeVisible()
    await expect(boss.getByText(/This is inside the park\./)).toBeVisible()
  })

  await test.step('a disabled account is signed out and cannot come back', async () => {
    const email = `leaver-${stamp}@example.com`
    await leaver.goto('/register')
    await leaver.getByLabel('Full name').fill('Leaving Soon')
    await leaver.getByLabel('Email').fill(email)
    await leaver.getByLabel('Password').fill('correct horse battery')
    await button(leaver, 'Create account').click()
    await expect(leaver.getByRole('heading', { name: /^Hello/ })).toBeVisible()

    await boss.goto('/admin/staff')
    await boss.getByLabel('Email of the citizen').fill(email)
    await button(boss, 'Disable account').click()
    await expect(boss.getByText('The account is disabled and signed out.')).toBeVisible()

    await leaver.goto('/account')
    await expect(leaver.getByRole('heading', { name: 'Sign in' })).toBeVisible()
    await leaver.getByLabel('Email').fill(email)
    await leaver.getByLabel('Password').fill('correct horse battery')
    await button(leaver, 'Sign in').click()
    await expect(leaver.getByText('Email or password is incorrect.')).toBeVisible()
  })
})
