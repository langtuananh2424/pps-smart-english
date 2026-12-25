import { expect, test, type Page } from '@playwright/test'

// FR-ADM-06 (D-262): màn Kết quả đầu vào, API giả; không tràn ngang ở máy tính và điện thoại.
const ok = (body: unknown) => ({ status: 200, contentType: 'application/json', body: JSON.stringify(body) })
const row = { id: 9, fullName: 'Nguyễn Thị Minh An', phoneMasked: '090***4567', testId: 1, testTitle: 'Kiểm tra đầu vào IELTS (đề mẫu)', kind: 'IELTS', guest: true, status: 'SUBMITTED', startedAt: '2026-12-25T01:00:00Z', submittedAt: '2026-12-25T01:30:00Z', overallBand: 4.5, overallLevel: null }
const rows = [row, { ...row, id: 8, fullName: null, phoneMasked: null, guest: false, status: 'IN_PROGRESS', submittedAt: null, overallBand: null }]
const skills = { LISTENING: { correct: 7, total: 11, percent: 63.64, band: 5, level: null }, READING: { correct: 3, total: 7, percent: 42.86, band: 4, level: null } }

async function shot(page: Page, name: string) {
  if (!process.env.SHOTS) return
  await page.waitForTimeout(500)
  await page.screenshot({ path: `${process.env.SHOTS}/${name}-${page.viewportSize()?.width}.png`, fullPage: true })
}

for (const [width, height] of [[1366, 850], [390, 844]]) {
  test(`giáo viên ${width}px: danh sách che số, chi tiết đủ số`, async ({ page }) => {
    await page.setViewportSize({ width, height })
    await page.route('**/api/**', async (route) => {
      const { pathname } = new URL(route.request().url())
      if (pathname === '/api/auth/refresh') return route.fulfill(ok({ accessToken: 't', expiresIn: 900, user: { id: 2, displayName: 'Cô Hà', role: 'TEACHER' } }))
      if (pathname === '/api/me/permissions') return route.fulfill(ok({ permissions: ['class.teach', 'placement.grade'] }))
      if (pathname === '/api/admin/placement/results') return route.fulfill(ok({ data: rows, nextCursor: null, total: 2 }))
      if (pathname === '/api/admin/placement/results/tests') return route.fulfill(ok([{ id: 1, title: row.testTitle }]))
      if (pathname === '/api/admin/placement/results/9') return route.fulfill(ok({ ...row, phone: '0901234567', skills }))
      return route.fulfill({ status: 404, contentType: 'application/json', body: '{"error":{"code":"x","message":"x"}}' })
    })
    const noOverflow = async () => expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(width)
    await page.goto('/quan-tri/dau-vao/ket-qua')
    await expect(page.getByText('090***4567')).toBeVisible()
    await noOverflow()
    await shot(page, '8-quan-tri-danh-sach')
    await page.getByRole('link', { name: /Nguyễn Thị Minh An/ }).click()
    await expect(page.getByRole('link', { name: '0901234567' })).toHaveAttribute('href', 'tel:0901234567')
    await noOverflow()
    await shot(page, '9-quan-tri-chi-tiet')
  })
}
