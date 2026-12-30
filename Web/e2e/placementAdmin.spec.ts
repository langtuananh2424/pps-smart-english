import { expect, test, type Page } from '@playwright/test'

// FR-ADM-06 (D-262, D-263): màn nhân viên của kiểm tra đầu vào, API giả; không tràn ngang ở máy tính và điện thoại.
const ok = (body: unknown) => ({ status: 200, contentType: 'application/json', body: JSON.stringify(body) })
const row = { id: 9, fullName: 'Nguyễn Thị Minh An', phoneMasked: '090***4567', testId: 1, testTitle: 'Kiểm tra đầu vào IELTS (đề mẫu)', kind: 'IELTS', guest: true, status: 'DONE', startedAt: '2026-12-25T01:00:00Z', submittedAt: '2026-12-25T01:30:00Z', overallBand: 4.5, overallLevel: null }
const sessionRef = { id: 3, name: 'Ca tối thứ Sáu, phụ huynh lớp Pre IELTS khai giảng tháng Một' }
const rows = [{ ...row, session: sessionRef }, { ...row, id: 8, fullName: null, phoneMasked: null, guest: false, status: 'IN_PROGRESS', submittedAt: null, overallBand: null }]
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
      if (pathname === '/api/admin/placement/results/sessions') return route.fulfill(ok([{ ...sessionRef, testTitle: row.testTitle }]))
      if (pathname === '/api/admin/placement/results/tests') return route.fulfill(ok([{ id: 1, title: row.testTitle }]))
      if (pathname === '/api/admin/placement/results/9') return route.fulfill(ok({ ...row, session: sessionRef, phone: '0901234567', skills }))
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

const room = 'https://meet.google.com/abc-defg-hij'
const url = 'https://smartenglish.example/kiem-tra-dau-vao?link=Zk3v9QpX2mN7rT5yBc8dLw1aHs6eJu4g'
const session = {
  ...sessionRef, testId: 1, testTitle: row.testTitle, url, roomUrl: room as string | null, maxUses: 10, usedCount: 4, expiresAt: '2099-01-01T00:00:00Z',
  closedAt: null as string | null, skillOrder: ['SPEAKING', 'LISTENING', 'READING', 'WRITING'], createdAt: '2026-12-25T01:00:00Z',
}
const essay = `The chart shows the number of visitors to three museums between 2010 and 2020.\n\nOverall, the science museum grew fastest, while the art gallery declined slightly.\n${'In 2010, about two million people visited each museum. '.repeat(6)}`
const paper = {
  attemptId: 9, fullName: 'Nguyễn Thị Minh An', phoneMasked: '090***4567', phone: '0901234567', testTitle: row.testTitle, sessionId: 3, sessionName: sessionRef.name,
  submittedAt: '2026-12-25T02:00:00Z', holder: null as { id: number; name: string } | null, mine: false, band: null as number | null,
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
  roomUrl: room, inRoom: true,
}
const paged = (data: unknown[]) => ok({ data, nextCursor: null, total: data.length })

// API giả; trả lại các lệnh ghi để test kiểm.
async function staff(page: Page, permissions: string[]) {
  let current = paper
  let sp = speaking
  let ses = session
  const writes: { path: string; body: Record<string, unknown> | null }[] = []
  await page.route('**/api/**', async (route) => {
    const request = route.request()
    const { pathname } = new URL(request.url())
    const path = `${request.method()} ${pathname.replace('/api', '')}`
    if (pathname === '/api/auth/refresh') return route.fulfill(ok({ accessToken: 't', expiresIn: 900, user: { id: 2, displayName: 'Cô Hà', role: 'TEACHER' } }))
    if (path === 'GET /me/permissions') return route.fulfill(ok({ permissions }))
    if (request.method() !== 'GET') writes.push({ path, body: request.postData() ? request.postDataJSON() : null })
    if (path === 'GET /admin/cms/placement/banks') return route.fulfill(ok([{ id: 1, title: row.testTitle, status: 'PUBLISHED', placementKind: 'IELTS' }]))
    if (path === 'GET /admin/cms/banks/1') return route.fulfill(ok({ bank: {}, questions: ['SPEAKING', 'LISTENING', 'READING', 'WRITING'].map((skill, id) => ({ id, skill })) }))
    if (path === 'GET /admin/placement/sessions') return route.fulfill(paged([ses, { ...ses, id: 4, name: 'Ca cũ', url: null, usedCount: 10 }]))
    if (path === 'POST /admin/placement/sessions') return route.fulfill(ok(ses))
    if (path === 'GET /admin/placement/sessions/3') return route.fulfill(ok(ses))
    if (path === 'PUT /admin/placement/sessions/3') return route.fulfill(ok((ses = { ...ses, ...request.postDataJSON() })))
    if (path === 'POST /admin/placement/sessions/3/close') return route.fulfill(ok((ses = { ...ses, closedAt: '2026-12-26T02:00:00Z' })))
    if (path === 'GET /admin/placement/sessions/3/attempts') return route.fulfill(paged([{ id: 9, fullName: row.fullName, phoneMasked: row.phoneMasked, startedAt: row.startedAt, status: 'GRADING' }]))
    if (path === 'GET /admin/placement/grading')
      return route.fulfill(paged([
        { ...paper, attemptId: 9, skill: 'SPEAKING', submittedAt: null, inRoom: true },
        { ...paper, attemptId: 10, skill: 'WRITING', fullName: 'Trần Bình', holder: { id: 7, name: 'Thầy Nguyễn Hoàng Nam' }, inRoom: false },
      ]))
    if (path === 'GET /admin/placement/grading/9') return route.fulfill(ok({ ...current, speaking: sp }))
    if (path === 'GET /admin/placement/grading/11') return route.fulfill(ok({ ...paper, attemptId: 11, writing: null, submittedAt: null, speaking: sp }))
    if (path === 'POST /admin/placement/grading/11/speaking/claim') {
      sp = { ...speaking, holder: { id: 2, name: 'Cô Hà' }, mine: true, canGrade: true, canRelease: true }
      return route.fulfill(ok({}))
    }
    if (path === 'PUT /admin/placement/grading/11/speaking') {
      sp = { ...sp, ...request.postDataJSON(), inRoom: false }
      return route.fulfill(ok({}))
    }
    if (path === 'POST /admin/placement/grading/9/claim') {
      current = { ...paper, holder: { id: 2, name: 'Cô Hà' }, mine: true, canGrade: true, canRelease: true }
      return route.fulfill(ok(current))
    }
    if (path === 'GET /admin/placement/results/9')
      return route.fulfill(ok({ ...row, status: 'IN_PROGRESS', overallBand: null, phone: '0901234567', skills, session: sessionRef, pendingSkills: ['WRITING'], manualSkills: { WRITING: { band: null, comment: null } }, examCode: 'ABCD2345', steps: [{ skill: 'SPEAKING', status: 'DONE' }, { skill: 'LISTENING', status: 'CURRENT' }] }))
    return route.fulfill({ status: 404, contentType: 'application/json', body: '{"error":{"code":"x","message":"x"}}' })
  })
  return writes
}

for (const [width, height] of [[1366, 850], [390, 844]]) {
  const noOverflow = async (page: Page) => expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(width)

  test(`quản trị ${width}px: tạo ca, đổi thứ tự, chép link, sửa, đóng`, async ({ page, context }) => {
    await context.grantPermissions(['clipboard-read', 'clipboard-write'])
    await page.setViewportSize({ width, height })
    const writes = await staff(page, ['cms.manage', 'student.view'])
    await page.goto('/quan-tri/dau-vao/link')
    await expect(page).toHaveURL(/\/quan-tri\/dau-vao\/ca-thi$/)
    await expect(page.getByText('4/10', { exact: true })).toBeVisible()
    await page.getByRole('button', { name: `Chép link ${session.name}` }).click()
    await expect(page.getByText('Đã chép.')).toBeVisible()
    expect(await page.evaluate(() => navigator.clipboard.readText())).toBe(url)
    await noOverflow(page)
    await shot(page, '10-ca-danh-sach')

    await page.getByRole('button', { name: 'Tạo ca' }).click()
    const dialog = page.getByRole('dialog')
    await expect(dialog.getByLabel('Số người')).toHaveValue('10')
    await dialog.getByLabel('Tên ca').fill(session.name)
    await dialog.getByRole('combobox').selectOption('1')
    await expect(dialog.getByRole('checkbox', { name: 'Nói' })).toBeChecked()
    const down = dialog.getByRole('button', { name: 'Đưa Nói xuống' })
    await down.focus()
    await page.keyboard.press('Enter')
    await page.keyboard.press('Enter')
    await expect(down).toBeFocused()
    await dialog.getByRole('button', { name: 'Đưa Viết lên' }).click()
    await expect(dialog.getByRole('button', { name: 'Đưa Viết lên' })).toBeFocused()
    await noOverflow(page)
    await shot(page, '11-ca-tao')
    await dialog.getByRole('button', { name: 'Tạo ca' }).click()
    await expect(dialog.getByLabel('Link làm bài')).toHaveValue(url)
    expect(writes.at(-1)!.body).toMatchObject({ testId: 1, maxUses: 10, skillOrder: ['LISTENING', 'READING', 'WRITING', 'SPEAKING'] })
    await dialog.getByRole('button', { name: 'Chép link' }).click()
    await expect(dialog.getByText('Đã chép.')).toBeVisible()
    await noOverflow(page)
    await shot(page, '12-ca-da-tao')
    await dialog.getByRole('link', { name: 'Chi tiết' }).click()

    await expect(page.getByRole('link', { name: row.fullName })).toBeVisible()
    await noOverflow(page)
    await shot(page, '13-ca-chi-tiet')
    await page.getByRole('button', { name: 'Sửa' }).click()
    await dialog.getByLabel('Tên ca').fill('Ca sáng thứ Bảy')
    await dialog.getByRole('button', { name: 'Lưu' }).click()
    await expect(page.getByRole('heading', { name: 'Ca sáng thứ Bảy' })).toBeVisible()
    await page.getByRole('button', { name: 'Đóng ca' }).click()
    await dialog.getByRole('button', { name: 'Đóng ca' }).click()
    await expect(page.getByText('Đã đóng')).toBeVisible()
    expect(writes.map((w) => w.path).slice(-2)).toEqual(['PUT /admin/placement/sessions/3', 'POST /admin/placement/sessions/3/close'])

    await page.goto('/quan-tri/dau-vao/ket-qua/9')
    await expect(page.getByText('ABCD2345')).toBeVisible()
    await expect(page.getByRole('table', { name: 'Tiến độ từng phần' })).toBeVisible()
    await expect(page.getByRole('link', { name: sessionRef.name })).toHaveAttribute('href', '/quan-tri/dau-vao/ca-thi/3')
    await noOverflow(page)
    await shot(page, '14-ket-qua-dang-lam')
  })

  test(`giáo viên ${width}px: chấm Viết`, async ({ page }) => {
    await page.setViewportSize({ width, height })
    await staff(page, ['class.teach', 'placement.grade'])
    await page.goto('/quan-tri/dau-vao/cham')
    await expect(page.getByText('Thầy Nguyễn Hoàng Nam')).toBeVisible()
    await expect(page.getByText('Đang chờ thi Nói')).toBeVisible()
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

  test(`giáo viên ${width}px: chấm Nói khi khách đang chờ`, async ({ page }) => {
    await page.setViewportSize({ width, height })
    const writes = await staff(page, ['class.teach', 'placement.grade'])
    await page.goto('/quan-tri/dau-vao/cham/11#noi')
    const noi = page.getByRole('region', { name: 'Phần Nói' })
    await expect(noi.getByText('Đang chờ thi Nói')).toBeVisible()
    await expect(page.getByRole('region', { name: 'Phần Viết' })).toHaveCount(0)
    await expect(noi.getByRole('link', { name: room })).toHaveAttribute('target', '_blank')
    await noi.getByRole('button', { name: 'Nhận chấm' }).click()
    await noi.getByRole('combobox', { name: 'Band' }).selectOption('6.5')
    await noi.getByRole('textbox', { name: 'Nhận xét' }).fill('Phát âm rõ')
    await noOverflow(page)
    await shot(page, '19-cham-noi')
    await noi.getByRole('button', { name: 'Lưu điểm' }).click()
    await expect(noi.getByText('Đã lưu.')).toBeVisible()
    await expect(noi.getByText('Đang chờ thi Nói')).toHaveCount(0)
    expect(writes.at(-1)!.body).toEqual({ band: 6.5, comment: 'Phát âm rõ' })
  })
}
