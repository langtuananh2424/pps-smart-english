import { expect, test, type Page } from '@playwright/test'

// #280–#283: ngân hàng câu hỏi không tràn ngang; lộ trình, màn Viết, màn chấm trong trình duyệt thật. Giả API ở tầng mạng.
// Đặt B1229_SHOTS=<thư mục> để lưu ảnh.
const shots = process.env.B1229_SHOTS
const ok = (body: unknown, status = 200) => ({ status, contentType: 'application/json', body: JSON.stringify(body) })
const user = { id: 1, displayName: 'Lan', role: 'STUDENT' }
type Reply = unknown | (() => ReturnType<typeof ok> | Promise<ReturnType<typeof ok>>)

async function mock(page: Page, permissions: string[], routes: Record<string, Reply>) {
  const sent: string[] = []
  await page.route('**/api/**', async (route) => {
    const p = new URL(route.request().url()).pathname
    if (route.request().method() !== 'GET') sent.push(p)
    if (p === '/api/auth/refresh') return route.fulfill(ok({ accessToken: 't', expiresIn: 900, user }))
    if (p === '/api/me/permissions') return route.fulfill(ok({ permissions }))
    if (p === '/api/me') return route.fulfill(ok({ ...user, email: 'lan@example.com', emailVerified: true, selfLevel: null }))
    const r = routes[p]
    if (r === undefined) return route.fulfill(ok({ error: { code: 'not_mocked', message: 'x' } }, 404))
    return route.fulfill(typeof r === 'function' ? await r() : ok(r))
  })
  return sent
}
const widths = (page: Page) => page.evaluate(() => ({ scroll: document.documentElement.scrollWidth, client: document.documentElement.clientWidth }))
const shot = (page: Page, name: string) => (shots ? page.screenshot({ path: shots + '/' + name + '.png', fullPage: true }) : undefined)

const C = '/api/admin/cms'
const title = 'IELTS Foundation · Mất gốc đến 4.5 cho người mới bắt đầu'
const bank = (id: number) => ({ id, title: 'Bộ ' + id + ' · Trắc nghiệm ngữ cảnh và điền từ theo đoạn văn dài', mode: 'PRACTICE', purpose: 'COURSE', isTrial: true, status: 'PUBLISHED', questionCount: 30, courseId: 1, courseTitle: title, topicId: 2, topicTitle: 'Unit 1 · Thì hiện tại đơn', updatedAt: '2026-12-14T06:05:00Z' })
const cms = {
  [C + '/courses']: { data: [{ id: 1, title, deliveryMode: 'SELF_PACED' }], nextCursor: null },
  [C + '/courses/1']: { course: { id: 1, title }, levels: [{ level: { id: 1, title: 'Level 1' }, topics: [{ topic: { id: 2, title: 'Unit 1 · Thì hiện tại đơn', skill: 'READING' }, lessons: [] }] }] },
  [C + '/banks']: { data: Array.from({ length: 20 }, (_, i) => bank(i + 1)), nextCursor: null, total: 60 },
  [C + '/banks/counts']: [{ courseId: 1, topicId: 2, total: 60, draft: 1 }],
}

for (const width of [375, 768, 1024, 1280]) {
  test('ngân hàng câu hỏi không cuộn ngang ở ' + width + 'px (#283)', async ({ page }) => {
    await page.setViewportSize({ width, height: 900 })
    await mock(page, ['cms.content', 'cms.manage'], cms)
    for (const [name, q] of [['mới tạo', ''], ['đã chọn chủ đề', '?course=1&topic=2']]) {
      await page.goto('/quan-tri/cms/ngan-hang' + q)
      await expect(page.getByRole('list', { name: 'Bộ câu hỏi' })).toBeVisible()
      const w = await widths(page)
      const box = await page.getByLabel('Tìm bộ câu hỏi').evaluate((e) => { const r = e.getBoundingClientRect(); const s = e.closest('section')!.getBoundingClientRect(); return { width: r.width, inside: r.right <= s.right + 0.5 } })
      await shot(page, 'ngan-hang-' + width + (q ? '-chu-de' : ''))
      expect.soft(w.scroll, name).toBe(w.client)
      expect.soft(box.inside, name + ': ô tìm nằm trong cột').toBe(true)
      expect.soft(box.width, name).toBeLessThanOrEqual(width < 768 ? width : 320)
    }
  })
}

test('lộ trình trang chủ: khóa tuần tự không ghi Trả phí, khóa trả phí có (#280)', async ({ page }) => {
  const topic = (id: number, status: string, lockReason: string | null) => ({ id, title: 'Unit ' + id, isFreeTrial: false, locked: status === 'LOCKED', lockReason, completedLessons: 0, totalLessons: 5, xpEarned: 0, status, lessons: [], banks: [] })
  await mock(page, ['learn.access'], {
    '/api/me/courses': [{ courseId: 7, slug: 'ielts-7', title: 'IELTS', targetType: 'IELTS', status: 'ACTIVE', expiresAt: null, lastActivityAt: null }],
    '/api/me/courses/7/roadmap': { levels: [{ id: 1, code: 'L1', title: 'Level 1', topics: [topic(1, 'IN_PROGRESS', null), topic(2, 'LOCKED', 'SEQUENTIAL'), topic(3, 'LOCKED', 'PAYWALL')] }], resume: null },
  })
  for (const width of [375, 768, 1280]) {
    await page.setViewportSize({ width, height: 900 })
    await page.goto('/')
    const items = page.getByRole('list', { name: 'Các chủ đề của Level 1' }).getByRole('listitem')
    await expect(items.nth(1)).toContainText('Hoàn thành Unit trước để mở')
    await expect(items.nth(1)).not.toContainText('Trả phí')
    await expect(items.nth(2)).toContainText('Mở khóa khi mua khóa học')
    await expect(items.nth(2)).toContainText('Trả phí')
    await shot(page, 'lo-trinh-' + width)
    const w = await widths(page)
    expect.soft(w.scroll, 'trang chủ ' + width).toBe(w.client)
  }
})

test('màn Viết: bấm đúp gửi một lần, 402 rồi tải lại vẫn còn chữ, gửi được thì ô trống (#281, #279)', async ({ page }) => {
  let turns = [{ role: 'CAM', text: 'Online learning?' }, { role: 'CAM', text: 'Vì sao?' }]
  let quota = true
  const sent = await mock(page, ['learn.access'], {
    '/api/me/writing': { data: [{ sessionId: 3, questionId: 8, status: 'ACTIVE', createdAt: 'x' }] },
    '/api/writing/sessions/3': () => ok({ sessionId: 3, status: 'ACTIVE', question: { id: 8, prompt: 'Online learning?', payload: {} }, createdAt: 'x', turns }),
    '/api/writing/sessions/3/answer': async () => {
      await new Promise((r) => setTimeout(r, 400))
      if (quota) return ok({ error: { code: 'quota_exceeded', message: 'hết', details: { products: [] } } }, 402)
      turns = [...turns, { role: 'STUDENT', text: 'Vì linh hoạt' }, { role: 'CAM', text: 'Ví dụ?' }]
      return ok({ jobId: null, sessionStatus: 'ACTIVE' }, 202)
    },
  })
  const answers = () => sent.filter((p) => p.endsWith('/answer')).length
  const box = page.getByLabel('Câu trả lời của bạn')
  await page.goto('/viet/8')
  await box.fill('Vì linh hoạt')
  await page.getByRole('button', { name: 'Gửi trả lời' }).dblclick()
  await expect(page.getByRole('link', { name: 'Mua thêm lượt' })).toHaveAttribute('href', '/vi-luot/mua-them')
  expect(answers()).toBe(1)
  quota = false
  await page.reload()
  await expect(box).toHaveValue('Vì linh hoạt')
  await page.getByRole('button', { name: 'Gửi trả lời' }).dblclick()
  await expect(page.getByText('Ví dụ?')).toBeVisible()
  await expect(box).toHaveValue('')
  expect(answers()).toBe(2)
  expect(await page.evaluate(() => sessionStorage.getItem('writing:answer:3'))).toBeNull()
  await page.reload()
  await expect(box).toHaveValue('')
})

test('màn chấm: tải lại tab khi chưa lưu thì trình duyệt hỏi, lưu xong thì không (#282)', async ({ page }) => {
  const A = '/api/classes/3/assignments'
  await mock(page, ['class.teach'], {
    '/api/classes/3': { info: { id: 3, courseId: 9, courseTitle: 'IELTS', name: 'Lớp A1', startsOn: '2026-12-01', endsOn: '2027-03-01', mode: 'ONLINE', capacity: 30, status: 'OPEN', activeMembers: 1 }, staff: [], members: [] },
    [A]: [{ id: 5, classId: 3, bankId: null, bankTitle: null, questionId: 77, questionType: 'WRITING', dueAt: '2027-01-10T00:00:00Z', status: 'ACTIVE', wholeClass: true, mode: null, recipients: 1, submitted: 1 }],
    [A + '/5/progress']: [{ userId: 21, displayName: 'Minh', status: 'SUBMITTED', attemptId: 91, submittedAt: '2026-12-28T00:00:00Z', aiScore: 70, maxScore: 100, finalScore: 70, teacherComment: null }],
    [A + '/5/submissions/91']: { assignmentId: 5, userId: 21, questionType: 'WRITING', submittedAt: '', writing: { sessionId: 1, status: 'SUBMITTED', question: { id: 77, prompt: 'x' }, turns: [], finalText: 'Dear sir', grade: null, createdAt: '' } },
    [A + '/5/attempts/91/grades']: [],
    [A + '/5/attempts/91/grade']: { id: 1, attemptId: 91, score: null, comment: 'Khá', gradedBy: 1, gradedAt: '2026-12-29T00:00:00Z' },
  })
  let asked = 0
  page.on('dialog', (d) => { asked++; void d.accept() })
  await page.goto('/giang-day/lop/3/bai-giao/5/bai-nop/91')
  const comment = page.getByLabel('Nhận xét', { exact: true })
  await comment.pressSequentially('Khá')
  await page.reload()
  expect(asked).toBe(1)
  await comment.pressSequentially('Khá')
  await page.getByRole('button', { name: 'Lưu nhận xét' }).click()
  await expect(page.getByText('Đã lưu nhận xét.')).toBeVisible()
  await page.reload()
  await expect(comment).toHaveValue('')
  expect(asked).toBe(1)
})
