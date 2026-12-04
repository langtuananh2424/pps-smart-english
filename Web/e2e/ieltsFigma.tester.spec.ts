import { expect, test, type Page } from '@playwright/test'

// Tester đợt Figma #25 (FR-EX-05, FR-AI-06): xoay màn hình, thanh audio Listening ở mobile, Cam thu lên header không chồng nút.
const ok = (body: unknown, status = 200) => ({ status, contentType: 'application/json', body: JSON.stringify(body) })
const mcq = (id: number, groupId: number) => ({ id, type: 'CONNECTIVE_MCQ', prompt: `Question ${id}: which statement matches?`, payload: {}, groupId,
  choices: [{ id: id * 10 + 1, label: 'A', content: 'True' }, { id: id * 10 + 2, label: 'B', content: 'False' }, { id: id * 10 + 3, label: 'C', content: 'Not given' }] })
const reading = {
  id: 7, title: 'The Mill Lane tool library', ielts: true, lessonId: null, isTrial: false, mode: 'PRACTICE', timeLimitSec: 3600, skill: 'READING',
  questions: [1, 2, 3, 4, 5, 6].map((i) => mcq(i, 1)),
  groups: [{ id: 1, title: 'The tool library', instruction: 'Choose TRUE, FALSE or NOT GIVEN', passageHtml: '<p>A · First paragraph.</p><p>B · Second paragraph.</p>', sortOrder: 0, hasAudio: false, audioDurationMs: null }],
}
const listening = {
  ...reading, title: 'A visit to the community garden', skill: 'LISTENING', playbackMode: 'FREE', playLimit: null,
  groups: [{ id: 1, title: 'Garden orientation · planting zones', instruction: 'Listen and choose', passageHtml: null, sortOrder: 0, hasAudio: true, audioDurationMs: 25_000 }],
}

async function open(page: Page, bank: object) {
  await page.route('**/api/**', (route) => {
    const { pathname } = new URL(route.request().url())
    const m = route.request().method()
    if (pathname === '/api/auth/refresh') return route.fulfill(ok({ accessToken: 't', expiresIn: 900, user: { id: 1, displayName: 'Lan', role: 'STUDENT' } }))
    if (pathname === '/api/me') return route.fulfill(ok({ displayName: 'Lan' }))
    if (pathname === '/api/banks/7') return route.fulfill(ok(bank))
    if (pathname === '/api/me/attempts') return route.fulfill(ok({ data: [], nextCursor: null }))
    if (pathname === '/api/banks/7/attempts' && m === 'POST') return route.fulfill(ok({ id: 9, bankId: 7, startedAt: 'x', timeLimitSec: 3600, mode: 'PRACTICE' }, 201))
    if (pathname === '/api/attempts/9/progress') return route.fulfill(ok({ attemptId: 9, paused: false, remainingSec: 3600, mode: 'PRACTICE' }))
    if (pathname === '/api/attempts/9/hints') return route.fulfill(ok([{ questionId: 1, hints: [{ id: 1, content: 'Tìm từ khóa trong đoạn A.', detail: null }] }]))
    if (pathname === '/api/attempts/9/draft') return route.fulfill(ok({ attemptId: 9, paused: false, mode: 'PRACTICE' }))
    return route.fulfill(ok({ error: { code: 'x', message: 'x' } }, 404))
  })
  await page.goto('/ielts/7')
  await page.getByRole('button', { name: 'Bắt đầu' }).click()
  await expect(page.getByRole('article', { name: 'Câu 1' })).toBeVisible()
}

type Box = { x: number; y: number; width: number; height: number }
const overlap = (a: Box, b: Box) => a.x < b.x + b.width && b.x < a.x + a.width && a.y < b.y + b.height && b.y < a.y + a.height

test('xoay điện thoại dọc -> ngang khi đang làm bài: không văng ra màn lỗi', async ({ page }) => {
  const errors: string[] = []
  page.on('pageerror', (e) => errors.push(e.message))
  await page.setViewportSize({ width: 390, height: 844 })
  await open(page, reading)
  await page.setViewportSize({ width: 844, height: 390 })
  await expect(page.getByRole('article', { name: 'Câu 1' })).toBeVisible()
  await expect(page.getByRole('button', { name: 'Xem lại' })).toBeVisible()
  expect(errors).toEqual([])
})

// Figma 283:3538: mobile không có nút Âm lượng (chỉ từ 640px).
test('Listening mobile 390: thanh audio không làm trang cuộn ngang, thanh tua trong màn hình, không có Âm lượng', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 })
  await open(page, listening)
  expect(await page.evaluate(() => document.scrollingElement!.scrollWidth)).toBeLessThanOrEqual(390)
  await expect(page.getByLabel('Tua audio')).toBeInViewport({ ratio: 1 })
  await expect(page.getByRole('button', { name: 'Âm lượng' })).toBeHidden()
})

test('Listening desktop 1440: có nút Âm lượng trong màn hình', async ({ page }) => {
  await page.setViewportSize({ width: 1440, height: 900 })
  await open(page, listening)
  await expect(page.getByRole('button', { name: 'Âm lượng' })).toBeInViewport({ ratio: 1 })
})

test('Listening EXAM mobile 390: thấy số lần nghe (luật nghe giới hạn lượt)', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 })
  await open(page, { ...listening, playbackMode: 'EXAM', playLimit: 2 })
  await expect(page.getByLabel('Tua audio')).toHaveCount(0)
  await expect(page.getByText(/lần nghe/)).toBeVisible()
})

for (const vp of [{ width: 390, height: 844 }, { width: 844, height: 390 }]) {
  test(`Cam thu lên header ${vp.width}x${vp.height}: không chồng Tạm dừng, đồng hồ, Aa, tên bài`, async ({ page }) => {
    await page.setViewportSize(vp)
    await open(page, reading)
    await page.getByRole('button', { name: 'Hỏi Cam' }).click()
    await page.getByRole('button', { name: 'Thu Cam lên đầu trang' }).click()
    await page.evaluate(() => window.scrollTo(0, 0))
    const cam = (await page.getByRole('button', { name: 'Đưa Cam về góc dưới' }).boundingBox())!
    const hits: string[] = []
    for (const [name, loc] of [
      ['Tạm dừng', page.getByRole('button', { name: 'Tạm dừng' })],
      ['đồng hồ', page.getByRole('timer')],
      ['Aa', page.getByRole('button', { name: 'Đổi cỡ chữ' })],
      ['tên bài', page.locator('main header').getByRole('heading')],
    ] as const) {
      const b = await loc.boundingBox()
      if (b && overlap(cam, b)) hits.push(name)
    }
    await page.screenshot({ path: test.info().outputPath('cam-docked.png') })
    expect(hits).toEqual([])
  })
}
