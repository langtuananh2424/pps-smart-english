import { expect, test, type Page } from '@playwright/test'

// D-262, D-263: link → phần tự chấm → Viết ngay → xin thi Nói hoặc chọn ca → thấy điểm (API giả).
const ok = (body: unknown, status = 200) => ({ status, contentType: 'application/json', body: JSON.stringify(body) })
const fail = (status: number, code: string) => ({ status, contentType: 'application/json', body: JSON.stringify({ error: { code, message: code } }) })

async function shot(page: Page, name: string) {
  if (!process.env.SHOTS) return
  await page.waitForTimeout(700) // chờ hết hiệu ứng
  await page.screenshot({ path: `${process.env.SHOTS}/${name}-${page.viewportSize()?.width}.png`, fullPage: true })
}

const title = 'IELTS đầu vào đủ kỹ năng (đề mẫu)'
const session = { id: 3, startsAt: '2026-12-27T01:00:00Z', entryUntil: '2026-12-27T01:15:00Z' }
const result = {
  attemptId: 7, testId: 1, testTitle: title, kind: 'IELTS', submittedAt: '2026-12-26T01:00:00Z', overallBand: null, recommendedCourse: null,
  skills: { LISTENING: { correct: 6, total: 8, percent: 75, band: 6 }, READING: { correct: 5, total: 8, percent: 62.5, band: 5.5 } },
  pendingSkills: ['WRITING'], manualSkills: {},
}
const done = {
  ...result, overallBand: 6, pendingSkills: [],
  manualSkills: { WRITING: { band: 6.5, comment: 'Bài đủ ý, bố cục rõ.\nCần kiểm tra lại mạo từ và thì của động từ.' } },
}
const writingQuestions = [
  { id: 21, skill: 'WRITING', type: 'WRITING', prompt: 'The chart shows how students travel to school. Summarise the main features.', payload: { task: 'Viết ít nhất 150 từ.', requiredWords: 150, ieltsTask: 'TASK1' } },
  { id: 22, skill: 'WRITING', type: 'WRITING', prompt: 'Some people think children should start school very early. Discuss.', payload: { task: 'Viết ít nhất 250 từ.', requiredWords: 250, ieltsTask: 'TASK2' } },
]

async function mock(page: Page) {
  const server = { stage: 'READY', submitted: false, drafts: [] as unknown[], submits: [] as unknown[], starts: [] as unknown[] }
  const live = () => ({
    stage: server.stage, code: 'K7MQ2WXA', session: null, sessionIssue: null,
    speaking: server.stage === 'CHOOSE_SESSION' ? { invited: false, roomUrl: null, requested: false } : null,
    writingRemainingSec: null, writingTimeLimitSec: 3600, serverNow: '2026-12-26T02:00:00Z', refreshSec: 1,
  })
  await page.route('**/api/**', async (route) => {
    const req = route.request()
    const path = new URL(req.url()).pathname
    const base = '/api/placement/attempts/7'
    if (path === '/api/auth/refresh') return route.fulfill(fail(401, 'no'))
    if (path === '/api/placement/links/resolve') return route.fulfill(ok({ testId: 1, title, kind: 'IELTS', questionCount: 1, timeLimitSec: 2400, questionsBySkill: { READING: 1, WRITING: 2 }, writingTimeLimitSec: 3600 }))
    if (path === '/api/placement/attempts') {
      server.starts.push(req.postDataJSON())
      return route.fulfill(ok({ attemptId: 7, guestToken: 'tok', title, startedAt: 'x', deadlineAt: 'y', timeLimitSec: 2400, remainingSec: 2400, live: true,
        questions: [{ id: 11, skill: 'READING', type: 'CHOICE_ONE', prompt: 'Why does Mai walk to school?', payload: null, choices: [{ id: 1, label: 'A', content: 'Her school is close' }] }] }, 201))
    }
    if (path === `${base}/draft`) return route.fulfill(ok({ remainingSec: 2300 }))
    if (path === `${base}/submit`) { server.submitted = true; return route.fulfill(ok({ submitted: true, result })) }
    if (path === base) return route.fulfill(ok({ status: 'SUBMITTED', remainingSec: 0, result: server.stage === 'DONE' ? done : result, live: live() }))
    if (path === `${base}/sessions`) return route.fulfill(ok([{ ...session, seatsLeft: 4 }, { id: 4, startsAt: '2026-12-28T12:30:00Z', entryUntil: '2026-12-28T12:45:00Z', seatsLeft: 1 }]))
    if (path === `${base}/session`) { server.stage = 'WAITING'; return route.fulfill(ok({})) }
    if (path === `${base}/writing/start`) return route.fulfill(ok({ deadlineAt: 'x', remainingSec: 3600, timeLimitSec: 3600, questions: writingQuestions, groups: [], draft: [] }))
    if (path === `${base}/writing/draft`) { server.drafts.push(req.postDataJSON()); return route.fulfill(ok({ remainingSec: 3500 })) }
    if (path === `${base}/writing/submit`) { server.submits.push(req.postDataJSON()); server.stage = 'GRADING'; return route.fulfill(ok({})) }
    if (path === `${base}/speaking`) return route.fulfill(ok(speakingSet))
    if (path === '/api/placement/resume') return route.fulfill(ok({ attemptId: 7, guestToken: 'tok2' }))
    return route.fulfill(fail(404, 'x'))
  })
  return server
}

const fits = async (page: Page) => expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(page.viewportSize()!.width)

for (const [width, height] of [[1366, 850], [390, 844]]) {
  test(`link → tự chấm → Viết ngay → thấy điểm, ${width}px`, async ({ page }) => {
    await page.setViewportSize({ width, height })
    const server = await mock(page)
    await page.goto('/kiem-tra-dau-vao?link=abc123')
    await expect(page.getByText('Làm Viết ngay sau phần này.')).toBeVisible()
    await fits(page)
    await shot(page, '1-form-link')
    await page.getByLabel('Họ và tên').fill('Nguyễn An')
    await page.getByLabel('Số điện thoại').fill('0912 345 678')
    await page.getByRole('button', { name: 'Bắt đầu' }).click()
    await expect(page).toHaveURL(/\/kiem-tra-dau-vao$/)
    expect(server.starts).toMatchObject([{ linkToken: 'abc123' }])
    await page.getByRole('radio', { name: /Her school is close/ }).click()
    await page.getByRole('button', { name: 'Nộp bài' }).click()
    await page.getByRole('alertdialog').getByRole('button', { name: 'Nộp bài' }).click()

    await expect(page.getByRole('heading', { name: 'Phần Viết' })).toBeVisible()
    await expect(page.getByText('K7MQ2WXA')).toBeVisible()
    await expect(page.getByLabel('Band tổng')).toHaveCount(0)
    await fits(page)
    await shot(page, '2-lam-viet')
    await page.getByRole('button', { name: 'Làm Viết ngay' }).click()
    await page.getByRole('textbox', { name: 'Bài viết, Bài 1' }).fill('The chart shows how students travel to school.')
    await expect(page.getByText('8/150 từ')).toBeVisible()
    await page.getByRole('button', { name: 'Bài 2' }).click()
    await page.getByRole('textbox', { name: 'Bài viết, Bài 2' }).fill('Some people agree.')
    await page.getByRole('button', { name: 'Bài 1' }).click()
    await expect.poll(() => server.drafts.length).toBeGreaterThan(0)
    await fits(page)
    await shot(page, '4-viet')
    server.stage = 'WRITING'
    await page.reload() // tải lại không mất bài
    await expect(page.getByRole('textbox', { name: 'Bài viết, Bài 1' })).toHaveValue(/The chart shows/)
    await page.getByRole('button', { name: 'Nộp bài' }).click()
    await page.getByRole('alertdialog').getByRole('button', { name: 'Nộp bài' }).click()
    await expect(page.getByText('Giáo viên đang chấm bài')).toBeVisible()
    expect(server.submits).toHaveLength(1)
    await fits(page)
    await shot(page, '5-cho-cham')

    server.stage = 'DONE' // điểm tự hiện, không tải lại
    await expect(page.getByLabel('Band tổng')).toHaveText('6.0')
    await expect(page.getByText(/Cần kiểm tra lại mạo từ/)).toBeVisible()
    await expect(page.getByRole('link', { name: /^Đăng (ký|nhập)$/ })).toHaveCount(0)
    await fits(page)
    await shot(page, '6-co-diem')
  })

  test(`nhập mã vào thi, ${width}px`, async ({ page }) => {
    await page.setViewportSize({ width, height })
    await mock(page)
    await page.goto('/kiem-tra-dau-vao?vao-thi=1')
    await expect(page.getByRole('heading', { name: 'Vào thi bằng mã' })).toBeVisible()
    await fits(page)
    await shot(page, '7-nhap-ma')
    await page.getByLabel('Số điện thoại').fill('0912345678')
    await page.getByLabel('Mã dự thi').fill('k7mq-2wxa')
    await page.keyboard.press('Enter')
    await expect(page.getByRole('heading', { name: 'Phần Viết' })).toBeVisible()
  })
}

// Đợt 3: trọn 4 kỹ năng, mời, vắng, thi lại, đủ band.
const four = {
  ...result, pendingSkills: ['WRITING', 'SPEAKING'],
}
const speakingSet = {
  groups: [],
  questions: [
    { id: 31, skill: 'SPEAKING', type: 'SPEAKING', prompt: 'Talk about your studies.', payload: { part: 1, prompt: 'Do you work or are you a student?' } },
    { id: 32, skill: 'SPEAKING', type: 'SPEAKING', prompt: 'Describe a trip you enjoyed.', payload: { part: 2, prompt: 'Describe a trip you enjoyed.', cueCard: ['where you went', 'who you went with', 'why you enjoyed it'] } },
  ],
}

async function mockFour(page: Page) {
  await mock(page)
  const s = { stage: 'READY', invited: false, requested: false, roomUrl: null as string | null, issue: null as string | null, booked: false, speakingCalls: 0, requests: 0 }
  const writingBand = { band: 6.5, comment: 'Bài đủ ý, bố cục rõ.' }
  const state = () => ({
    status: 'SUBMITTED', remainingSec: 0,
    result: s.stage === 'DONE'
      ? { ...four, overallBand: 6.5, pendingSkills: [], manualSkills: { WRITING: writingBand, SPEAKING: { band: 7, comment: 'Phát âm rõ, trả lời trôi chảy.' } } }
      : four,
    live: {
      stage: s.stage, code: 'K7MQ2WXA', session: s.booked ? session : null, sessionIssue: s.issue, writingRemainingSec: null,
      writingTimeLimitSec: 3600, serverNow: '2026-12-26T02:00:00Z', refreshSec: 1,
      speaking: s.stage === 'READY' ? null : { invited: s.invited, roomUrl: s.roomUrl, requested: s.requested },
    },
  })
  const base = '**/api/placement/attempts/7'
  await page.route('**/api/placement/links/resolve', (r) => r.fulfill(ok({ testId: 1, title, kind: 'IELTS', questionCount: 1, timeLimitSec: 2400, questionsBySkill: { READING: 1, WRITING: 2, SPEAKING: 2 }, writingTimeLimitSec: 3600 })))
  await page.route(base, (r) => r.fulfill(ok(state())))
  await page.route(`${base}/submit`, (r) => r.fulfill(ok({ submitted: true, result: four })))
  await page.route(`${base}/session`, (r) => {
    Object.assign(s, { booked: true, requested: false, issue: null, stage: 'WAITING' })
    return r.fulfill(ok({}))
  })
  await page.route(`${base}/speaking/request`, (r) => {
    s.requests++
    Object.assign(s, { requested: true, issue: null, stage: 'SPEAKING' })
    return r.fulfill(ok({}))
  })
  await page.route(`${base}/writing/submit`, (r) => { s.stage = 'CHOOSE_SESSION'; return r.fulfill(ok({})) })
  await page.route(`${base}/speaking`, (r) => { s.speakingCalls++; return r.fulfill(ok(speakingSet)) })
  return s
}

// Link → tự chấm → Viết ngay → tới màn Thi Nói.
async function toSpeaking(page: Page, s: Awaited<ReturnType<typeof mockFour>>) {
  await page.goto('/kiem-tra-dau-vao?link=abc123')
  await expect(page.getByText('Làm Viết ngay sau phần này. Phần Nói hẹn với giáo viên.')).toBeVisible()
  await fits(page)
  await shot(page, '1-form-link')
  await page.getByLabel('Họ và tên').fill('Nguyễn An')
  await page.getByLabel('Số điện thoại').fill('0912 345 678')
  await page.getByRole('button', { name: 'Bắt đầu' }).click()
  await page.getByRole('radio', { name: /Her school is close/ }).click()
  await page.getByRole('button', { name: 'Nộp bài' }).click()
  await page.getByRole('alertdialog').getByRole('button', { name: 'Nộp bài' }).click()
  await page.getByRole('button', { name: 'Làm Viết ngay' }).click()
  await page.getByRole('textbox', { name: 'Bài viết, Bài 1' }).fill('The chart shows how students travel.')
  expect(s.speakingCalls).toBe(0)
  await page.getByRole('button', { name: 'Nộp bài' }).click()
  await page.getByRole('alertdialog').getByRole('button', { name: 'Nộp bài' }).click()
  await expect(page.getByRole('heading', { name: 'Thi Nói', level: 1 })).toBeFocused()
  await expect(page.getByRole('heading', { name: 'Hoặc chọn ca' })).toBeVisible()
  await expect(page.getByText('why you enjoyed it')).toBeVisible()
  await fits(page)
  await shot(page, '2-thi-noi')
}

for (const [width, height] of [[1366, 850], [390, 844]]) {
  test(`4 kỹ năng: xin thi ngay → được duyệt → band tổng, ${width}px`, async ({ page }) => {
    await page.setViewportSize({ width, height })
    const s = await mockFour(page)
    await toSpeaking(page, s)
    await page.getByRole('button', { name: 'Xin thi ngay' }).click()
    await expect(page.getByText('Đang chờ giáo viên duyệt')).toBeVisible()
    await expect(page.getByRole('button', { name: 'Bỏ yêu cầu' })).toBeVisible()
    await fits(page)
    await shot(page, '3-cho-duyet')
    Object.assign(s, { requested: false, invited: true, roomUrl: 'https://meet.example.com/abc-defg-hij' })
    await expect(page.getByRole('link', { name: 'Vào phòng' })).toHaveAttribute('target', '_blank')
    await expect(page).toHaveTitle('Đến lượt bạn thi Nói')
    await fits(page)
    await shot(page, '4-moi-co-link')
    s.roomUrl = null
    await expect(page.getByText('Giáo viên sẽ hướng dẫn vào phòng.')).toBeVisible()
    expect(s.speakingCalls).toBe(1) // đề Nói không tải lại khi chặng đổi
    s.stage = 'DONE'
    await expect(page.getByLabel('Band tổng')).toHaveText('6.5')
    await expect(page.getByText('Phát âm rõ, trả lời trôi chảy.')).toBeVisible()
    await fits(page)
    await shot(page, '5-du-band')
  })

  test(`4 kỹ năng: hẹn lại → chọn ca → vắng → xin thi ngay, ${width}px`, async ({ page }) => {
    await page.setViewportSize({ width, height })
    const s = await mockFour(page)
    await toSpeaking(page, s)
    await page.getByRole('button', { name: 'Xin thi ngay' }).click()
    await expect(page.getByText('Đang chờ giáo viên duyệt')).toBeVisible()
    Object.assign(s, { requested: false, issue: 'DECLINED', stage: 'CHOOSE_SESSION' })
    await expect(page.getByText('Giáo viên chưa thi ngay được. Hãy chọn ca.')).toBeVisible()
    await fits(page)
    await shot(page, '6-hen-lai')
    await page.getByRole('button', { name: /^Chọn ca 08:00/ }).click()
    await expect(page.getByRole('heading', { name: 'Chờ tới ca thi Nói' })).toBeVisible()
    await expect(page.getByRole('button', { name: 'Đổi ca' })).toBeVisible()
    await fits(page)
    await shot(page, '7-cho-ca')
    Object.assign(s, { stage: 'CHOOSE_SESSION', issue: 'ABSENT', booked: false })
    await page.reload()
    await expect(page.getByText('Bạn đã vắng phần Nói. Hãy xin thi lại hoặc chọn ca khác.')).toBeVisible()
    await fits(page)
    await shot(page, '8-vang')
    await page.getByRole('button', { name: 'Xin thi ngay' }).click()
    await expect(page.getByText('Đang chờ giáo viên duyệt')).toBeVisible()
    expect(s.requests).toBe(2)
  })
}
