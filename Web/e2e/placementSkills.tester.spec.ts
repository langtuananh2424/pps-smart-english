import { expect, test, type Page } from '@playwright/test'

// Tester, D-269: chọn kỹ năng của ca và kết quả lượt thiếu kỹ năng trên trình duyệt thật; API giả.
const ok = (body: unknown) => ({ status: 200, contentType: 'application/json', body: JSON.stringify(body) })
const session = {
  id: 3, name: 'Ca tối thứ Sáu', testId: 1, testTitle: 'Kiểm tra đầu vào IELTS (đề mẫu)', url: 'https://smartenglish.example/kiem-tra-dau-vao?link=abc', roomUrl: null, maxUses: 10, usedCount: 4,
  expiresAt: '2099-01-01T00:00:00Z', closedAt: null, skillOrder: null, skills: null as string[] | null, listenLimit: 1, createdAt: '2026-12-25T01:00:00Z',
}
const shot = async (page: Page, name: string) => { if (process.env.SHOTS) await page.screenshot({ path: `${process.env.SHOTS}/${name}-${page.viewportSize()!.width}.png`, fullPage: true }) }

for (const [width, height] of [[1366, 850], [390, 844]]) {
  const fits = async (page: Page) => expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(width)

  test(`quản trị ${width}px: bật tắt kỹ năng bằng chuột và bàn phím, lưu đúng`, async ({ page }) => {
    await page.setViewportSize({ width, height })
    let saved: Record<string, unknown> | null = null
    await page.route('**/api/**', async (route) => {
      const request = route.request()
      const path = `${request.method()} ${new URL(request.url()).pathname.replace('/api', '')}`
      if (path.endsWith('/auth/refresh')) return route.fulfill(ok({ accessToken: 't', expiresIn: 900, user: { id: 2, displayName: 'Cô Hà', role: 'TEACHER' } }))
      if (path === 'GET /me/permissions') return route.fulfill(ok({ permissions: ['cms.manage'] }))
      if (path === 'GET /admin/cms/banks/1') return route.fulfill(ok({ bank: {}, questions: ['SPEAKING', 'LISTENING', 'READING', 'GRAMMAR', 'WRITING'].map((skill, id) => ({ id, skill })) }))
      if (path === 'GET /admin/placement/sessions/3') return route.fulfill(ok({ ...session, ...saved }))
      if (path === 'PUT /admin/placement/sessions/3') return route.fulfill(ok({ ...session, ...(saved = request.postDataJSON()) }))
      if (path === 'GET /admin/placement/sessions/3/attempts') return route.fulfill(ok({ data: [], nextCursor: null, total: 0 }))
      return route.fulfill({ status: 404, contentType: 'application/json', body: '{"error":{"code":"x","message":"x"}}' })
    })
    await page.goto('/quan-tri/dau-vao/ca-thi/3')
    await page.getByRole('button', { name: 'Sửa' }).click()
    const dialog = page.getByRole('dialog')
    await expect(dialog.getByRole('checkbox')).toHaveCount(5)
    await dialog.getByRole('checkbox', { name: 'Nói' }).click()
    await dialog.getByRole('checkbox', { name: 'Ngữ pháp' }).focus()
    await page.keyboard.press('Space')
    await page.keyboard.press('Tab') // ô bật tắt rồi tới nút Lên của cùng dòng
    await expect(dialog.getByRole('button', { name: 'Đưa Ngữ pháp lên' })).toBeFocused()
    await fits(page)
    const box = await dialog.getByRole('checkbox', { name: 'Đọc' }).locator('..').boundingBox()
    if (width < 768) expect(Math.min(box!.width, box!.height)).toBeGreaterThanOrEqual(44)
    await shot(page, 'ky-nang-ca')
    await dialog.getByRole('button', { name: 'Lưu' }).click()
    await expect(page.getByText('Nghe → Đọc → Viết')).toBeVisible()
    expect(saved!.skills).toEqual(['LISTENING', 'READING', 'WRITING'])
    await fits(page)
  })

  test(`học viên ${width}px: lượt thiếu kỹ năng nằm cạnh band tổng cũ`, async ({ page }) => {
    await page.setViewportSize({ width, height })
    const base = { testId: 1, testTitle: session.testTitle, kind: 'IELTS', submittedAt: 'x', overallLevel: null, pendingSkills: [], recommendedCourse: { courseId: 3, slug: 'pre-ielts', title: 'Pre IELTS' } }
    const full = { ...base, attemptId: 1, overallBand: 4.5, skills: { READING: { correct: 3, total: 7, percent: 42.86, band: 4.5, level: null } } }
    const partial = { ...base, attemptId: 2, overallBand: null, partial: true, skills: {}, manualSkills: { WRITING: { band: 5.5, percent: null, level: null, comment: 'Bố cục rõ.' } } }
    await page.route('**/api/**', async (route) => {
      const { pathname } = new URL(route.request().url())
      if (pathname === '/api/auth/refresh') return route.fulfill(ok({ accessToken: 't', expiresIn: 900, user: { id: 1, displayName: 'Lan', role: 'STUDENT' } }))
      if (pathname === '/api/me/placement') return route.fulfill(ok({ result: partial, results: [partial, full] }))
      if (pathname === '/api/placement/my-live') return route.fulfill(ok({ attemptId: null }))
      if (pathname === '/api/placement/tests') return route.fulfill(ok([{ id: 1, kind: 'IELTS', title: session.testTitle, questionCount: 7, timeLimitSec: 1800, questionsBySkill: { READING: 7 } }]))
      return route.fulfill({ status: 404, contentType: 'application/json', body: '{"error":{"code":"x","message":"x"}}' })
    })
    await page.goto('/kiem-tra-dau-vao')
    await expect(page.getByText('Kết quả tính riêng từng kỹ năng.')).toBeVisible()
    await expect(page.getByLabel('Band tổng')).toBeVisible()
    await expect(page.getByText('Tạm tính', { exact: true })).toHaveCount(1)
    expect(await page.locator('main').innerText()).not.toMatch(/null|undefined|NaN/)
    await fits(page)
    await shot(page, 'ket-qua-partial')
  })
}
