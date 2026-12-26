import { expect, test, type Page } from '@playwright/test'

// FR-ADM-06 (D-262): màn Kết quả đầu vào, API giả; không tràn ngang ở máy tính và điện thoại.
const ok = (body: unknown) => ({ status: 200, contentType: 'application/json', body: JSON.stringify(body) })
const row = { id: 9, fullName: 'Nguyễn Thị Minh An', phoneMasked: '090***4567', testId: 1, testTitle: 'Kiểm tra đầu vào IELTS (đề mẫu)', kind: 'IELTS', guest: true, status: 'DONE', startedAt: '2026-12-25T01:00:00Z', submittedAt: '2026-12-25T01:30:00Z', overallBand: 4.5, overallLevel: null }
const linkRef = { id: 5, note: 'Gửi nhóm phụ huynh lớp Pre IELTS khai giảng tháng Một qua Zalo' }
const rows = [{ ...row, link: linkRef }, { ...row, id: 8, fullName: null, phoneMasked: null, guest: false, status: 'IN_PROGRESS', submittedAt: null, overallBand: null }]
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
      if (pathname === '/api/admin/placement/results/links') return route.fulfill(ok([{ ...linkRef, testTitle: row.testTitle }]))
      if (pathname === '/api/admin/placement/results/tests') return route.fulfill(ok([{ id: 1, title: row.testTitle }]))
      if (pathname === '/api/admin/placement/results/9') return route.fulfill(ok({ ...row, link: { id: 6, note: null }, phone: '0901234567', skills }))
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

const session = { id: 3, startsAt: '2099-01-02T01:00:00Z', entryUntil: '2099-01-02T01:30:00Z', capacity: 10, booked: 4, status: 'OPEN' }
const link = { id: 5, testId: 1, testTitle: row.testTitle, maxUses: 0, usedCount: 12, expiresAt: '2099-01-01T00:00:00Z', revokedAt: null, note: 'Gửi nhóm phụ huynh lớp Pre IELTS khai giảng tháng Một qua Zalo', createdAt: '2026-12-25T01:00:00Z' }
const essay = `The chart shows the number of visitors to three museums between 2010 and 2020.\n\nOverall, the science museum grew fastest, while the art gallery declined slightly.\n${'In 2010, about two million people visited each museum. '.repeat(6)}`
const paper = {
  attemptId: 9, fullName: 'Nguyễn Thị Minh An', phoneMasked: '090***4567', phone: '0901234567', testTitle: row.testTitle, sessionId: 3,
  sessionStartsAt: session.startsAt, submittedAt: '2026-12-25T02:00:00Z', holder: null as { id: number; name: string } | null, mine: false, band: null as number | null,
  gradedAt: null, comment: null as string | null, canGrade: false, canRelease: false, skills,
  writing: { questions: [
    { id: 1, prompt: 'Writing Task 1', promptHtml: '<p><strong>Task 1.</strong> Summarise the information in the chart.</p>', payload: { task: 'Write at least 150 words.', requiredWords: 150 }, media: [], text: essay, wordCount: 162 },
    { id: 2, prompt: 'Some people think children should start school early. Discuss.', promptHtml: null, payload: null, media: [], text: 'Nowadays many parents...', wordCount: 3 },
  ] },
}
const cue = 'Describe a place in your town that you like to visit.'
const speaking = {
  questions: [
    { id: 20, prompt: 'Do you work or are you a student?', payload: { part: 1, prompt: 'Do you work or are you a student?' }, media: [] },
    { id: 21, prompt: cue, payload: { part: 2, prompt: cue, cueCard: ['where the place is', 'how often you go there', 'and explain why you like it'] }, media: [] },
  ],
  holder: null as { id: number; name: string } | null, mine: false, canGrade: false, canRelease: false, band: null as number | null, comment: null as string | null, gradedAt: null,
  invitedAt: null as string | null, roomUrl: null as string | null, sessionId: 4, sessionRoomUrl: 'https://meet.google.com/abc-defg-hij', absentAt: null, retake: false, available: true,
}
const roomSession = { ...session, roomUrl: speaking.sessionRoomUrl }
const paged = (data: unknown[]) => ok({ data, nextCursor: null, total: data.length })

async function staff(page: Page, permissions: string[]) {
  let current = paper
  let sp = speaking
  await page.route('**/api/**', async (route) => {
    const { pathname, searchParams } = new URL(route.request().url())
    const path = `${route.request().method()} ${pathname.replace('/api', '')}`
    if (pathname === '/api/auth/refresh') return route.fulfill(ok({ accessToken: 't', expiresIn: 900, user: { id: 2, displayName: 'Cô Hà', role: 'TEACHER' } }))
    if (path === 'GET /me/permissions') return route.fulfill(ok({ permissions }))
    if (path === 'GET /admin/placement/links') return route.fulfill(paged([link, { ...link, id: 4, maxUses: 1, usedCount: 1, note: null }]))
    if (path === 'POST /admin/placement/links') return route.fulfill(ok({ id: 5, url: 'https://smartenglish.example/kiem-tra-dau-vao?link=Zk3v9QpX2mN7rT5yBc8dLw1aHs6eJu4g' }))
    if (path === 'GET /admin/placement/links/5') return route.fulfill(ok(link))
    if (path === 'GET /admin/placement/links/5/attempts') return route.fulfill(paged([{ id: 9, fullName: row.fullName, phoneMasked: row.phoneMasked, startedAt: row.startedAt, status: 'GRADING' }]))
    if (path === 'GET /admin/cms/placement/banks') return route.fulfill(ok([{ id: 1, title: row.testTitle, status: 'PUBLISHED' }]))
    if (path === 'GET /admin/placement/sessions') return route.fulfill(paged(searchParams.get('scope') === 'PAST' ? [] : [roomSession, { ...session, id: 4, booked: 0, status: 'CANCELLED' }]))
    if (path === 'GET /admin/placement/grading') return route.fulfill(paged([{ ...paper, skill: 'WRITING', holder: { id: 7, name: 'Thầy Nguyễn Hoàng Nam' } }, { ...paper, attemptId: 10, skill: 'SPEAKING', fullName: 'Trần Bình', band: 6.5, holder: { id: 2, name: 'Cô Hà' }, mine: true }]))
    if (path === 'GET /admin/placement/grading/9') return route.fulfill(ok({ ...current, speaking: sp }))
    if (path === 'POST /admin/placement/grading/9/speaking/claim') {
      sp = { ...speaking, holder: { id: 2, name: 'Cô Hà' }, mine: true, canGrade: true, canRelease: true }
      return route.fulfill(ok({}))
    }
    if (path === 'POST /admin/placement/grading/9/speaking/invite') {
      sp = { ...sp, invitedAt: '2026-12-25T03:00:00Z', roomUrl: speaking.sessionRoomUrl }
      return route.fulfill(ok({}))
    }
    if (path === 'POST /admin/placement/grading/9/claim') {
      current = { ...paper, holder: { id: 2, name: 'Cô Hà' }, mine: true, canGrade: true, canRelease: true }
      return route.fulfill(ok(current))
    }
    if (path === 'GET /admin/placement/results/9')
      return route.fulfill(ok({ ...row, status: 'BOOKED', overallBand: null, phone: '0901234567', skills, session, link: { id: link.id, note: link.note }, pendingSkills: ['WRITING'], manualSkills: { WRITING: { band: null, comment: null } }, examCode: 'ABCD2345' }))
    return route.fulfill({ status: 404, contentType: 'application/json', body: '{"error":{"code":"x","message":"x"}}' })
  })
}

for (const [width, height] of [[1366, 850], [390, 844]]) {
  const noOverflow = async (page: Page) => expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(width)

  test(`quản trị ${width}px: link và ca thi`, async ({ page }) => {
    await page.setViewportSize({ width, height })
    await staff(page, ['cms.manage', 'student.view'])
    await page.goto('/quan-tri/dau-vao/link')
    await expect(page.getByText('12/không giới hạn')).toBeVisible()
    await noOverflow(page)
    await shot(page, '10-link-danh-sach')
    await page.getByRole('button', { name: 'Tạo link' }).click()
    const dialog = page.getByRole('dialog')
    await expect(dialog.getByLabel('Số lượt')).toHaveValue('1')
    await noOverflow(page)
    await shot(page, '11-link-tao')
    await dialog.getByRole('combobox').click()
    await page.getByRole('listbox').getByRole('option', { name: row.testTitle }).click()
    await dialog.getByRole('button', { name: 'Tạo link' }).click()
    await expect(dialog.getByRole('button', { name: 'Chép link' })).toBeVisible()
    await noOverflow(page)
    await shot(page, '12-link-da-tao')

    await page.goto('/quan-tri/dau-vao/link/5')
    await expect(page.getByRole('link', { name: row.fullName })).toBeVisible()
    await noOverflow(page)
    await shot(page, '13-link-chi-tiet')

    await page.goto('/quan-tri/dau-vao/ca-thi')
    await expect(page.getByText('4/10')).toBeVisible()
    await noOverflow(page)
    await shot(page, '14-ca-thi')
    await page.getByRole('button', { name: 'Tạo ca' }).click()
    await expect(page.getByRole('dialog').getByLabel('Số chỗ')).toHaveValue('10')
    await expect(page.getByRole('dialog').getByLabel('Link phòng Nói')).toBeVisible()
    await noOverflow(page)
    await shot(page, '15-ca-thi-tao')

    await page.goto('/quan-tri/dau-vao/ket-qua/9')
    await expect(page.getByText('ABCD2345')).toBeVisible()
    await expect(page.getByRole('button', { name: 'Gỡ chỗ' })).toBeVisible()
    await expect(page.getByRole('link', { name: link.note })).toHaveAttribute('href', '/quan-tri/dau-vao/link/5')
    await noOverflow(page)
    await shot(page, '16-ket-qua-chi-tiet-ca')
  })

  test(`giáo viên ${width}px: chấm Viết`, async ({ page }) => {
    await page.setViewportSize({ width, height })
    await staff(page, ['class.teach', 'placement.grade'])
    await page.goto('/quan-tri/dau-vao/cham')
    await expect(page.getByText('Thầy Nguyễn Hoàng Nam')).toBeVisible()
    await noOverflow(page)
    await shot(page, '17-cham-danh-sach')
    await page.goto('/quan-tri/dau-vao/cham/9')
    const viet = page.getByRole('region', { name: 'Phần Viết' })
    await viet.getByRole('button', { name: 'Nhận chấm' }).click()
    await expect(viet.getByRole('button', { name: 'Lưu điểm' })).toBeVisible()
    const prompt = await page.getByRole('region', { name: 'Đề bài 1' }).boundingBox()
    const answer = await page.getByRole('region', { name: 'Bài viết 1' }).boundingBox()
    if (width > 768) expect(answer!.x).toBeGreaterThan(prompt!.x + prompt!.width - 1)
    else expect(answer!.y).toBeGreaterThan(prompt!.y + prompt!.height - 1)
    await noOverflow(page)
    await shot(page, '18-cham-bai')
  })

  test(`giáo viên ${width}px: chấm Nói`, async ({ page }) => {
    await page.setViewportSize({ width, height })
    await staff(page, ['class.teach', 'placement.grade'])
    await page.goto('/quan-tri/dau-vao/cham/9#noi')
    const noi = page.getByRole('region', { name: 'Phần Nói' })
    await expect(noi.getByRole('button', { name: 'Nhận chấm' })).toBeInViewport()
    await noi.getByRole('button', { name: 'Nhận chấm' }).click()
    await expect(noi.getByRole('textbox', { name: 'Link phòng Nói' })).toHaveValue(speaking.sessionRoomUrl)
    await noOverflow(page)
    await noi.getByRole('button', { name: 'Mời vào thi' }).click()
    await expect(noi.getByRole('button', { name: 'Mời lại' })).toBeVisible()
    await expect(noi.getByRole('link', { name: speaking.sessionRoomUrl })).toHaveAttribute('target', '_blank')
    await noOverflow(page)
    await shot(page, '19-cham-noi')
    if (process.env.SHOTS) await noi.screenshot({ path: `${process.env.SHOTS}/20-khoi-noi-${width}.png` })
  })
}
