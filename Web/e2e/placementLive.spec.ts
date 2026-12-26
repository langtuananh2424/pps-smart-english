import { expect, test, type Page } from '@playwright/test'

// D-263: link → làm lần lượt từng phần theo thứ tự của ca → chờ chấm → đủ band (API giả).
const ok = (body: unknown, status = 200) => ({ status, contentType: 'application/json', body: JSON.stringify(body) })
const fail = (status: number, code: string) => ({ status, contentType: 'application/json', body: JSON.stringify({ error: { code, message: code } }) })

async function shot(page: Page, name: string) {
  if (!process.env.SHOTS) return
  await page.waitForTimeout(700) // chờ hết hiệu ứng
  await page.screenshot({ path: `${process.env.SHOTS}/${name}-${page.viewportSize()?.width}.png`, fullPage: true })
}

const title = 'IELTS đầu vào đủ kỹ năng (đề mẫu)'
const BASE = '/api/placement/attempts/7'
const LIMIT: Record<string, number | null> = { SPEAKING: null, LISTENING: 1800, READING: 3600, WRITING: 3600 }
const NAME: Record<string, string> = { SPEAKING: 'Nói', LISTENING: 'Nghe', READING: 'Đọc', WRITING: 'Viết' }
const choice = (id: number, prompt: string) => ({ id, type: 'CHOICE_ONE', prompt, payload: null, choices: [{ id: id * 10, label: 'A', content: 'Her school is close' }, { id: id * 10 + 1, label: 'B', content: 'She has no bike' }] })
const PAPER: Record<string, unknown[]> = {
  LISTENING: [{ ...choice(11, 'What time does the class start?'), skill: 'LISTENING' }],
  READING: [{ ...choice(12, 'Why does Mai walk to school?'), skill: 'READING' }],
  WRITING: [
    { id: 21, skill: 'WRITING', type: 'WRITING', prompt: 'The chart shows how students travel to school. Summarise the main features.', payload: { task: 'Viết ít nhất 150 từ.', requiredWords: 150, ieltsTask: 'TASK1' } },
    { id: 22, skill: 'WRITING', type: 'WRITING', prompt: 'Some people think children should start school very early. Discuss.', payload: { task: 'Viết ít nhất 250 từ.', requiredWords: 250, ieltsTask: 'TASK2' } },
  ],
}
const speakingSet = {
  groups: [],
  questions: [
    { id: 31, skill: 'SPEAKING', type: 'SPEAKING', prompt: 'Talk about your studies.', payload: { part: 1, prompt: 'Do you work or are you a student?' } },
    { id: 32, skill: 'SPEAKING', type: 'SPEAKING', prompt: 'Describe a trip you enjoyed.', payload: { part: 2, prompt: 'Describe a trip you enjoyed.', cueCard: ['where you went', 'who you went with', 'why you enjoyed it'] } },
  ],
}

async function mock(page: Page, order: string[]) {
  const server = { order: [...order], done: [] as string[], started: new Set<string>(), starts: [] as unknown[], graded: false, speakingCalls: 0 }
  const next = () => server.order.find((s) => !server.done.includes(s))
  const state = () => {
    const current = next()
    const stage = !current ? (server.graded ? 'DONE' : 'GRADING') : current === 'SPEAKING' ? 'SPEAKING' : server.started.has(current) ? 'RUNNING' : 'READY'
    const skills = Object.fromEntries(server.done.filter((s) => s === 'LISTENING' || s === 'READING').map((s) => [s, { correct: 6, total: 8, percent: 75, band: 6 }]))
    const speakingOpen = current === 'SPEAKING' || (server.done.includes('SPEAKING') && !server.graded)
    return {
      status: current ? 'IN_PROGRESS' : 'SUBMITTED', remainingSec: 0,
      result: !server.done.length ? null : {
        attemptId: 7, testId: 1, testTitle: title, kind: 'IELTS', submittedAt: '2026-12-26T01:00:00Z', recommendedCourse: null,
        overallBand: server.graded ? 6.5 : null, skills, pendingSkills: server.graded ? [] : ['WRITING', 'SPEAKING'],
        manualSkills: server.graded ? { WRITING: { band: 6.5, comment: 'Bài đủ ý, bố cục rõ.\nCần kiểm tra lại mạo từ.' }, SPEAKING: { band: 7, comment: 'Phát âm rõ, trả lời trôi chảy.' } } : {},
      },
      live: {
        stage, code: 'K7MQ2WXA', remainingSec: null, serverNow: '2026-12-26T02:00:00Z', refreshSec: 1,
        steps: server.order.map((skill) => ({ skill, timeLimitSec: LIMIT[skill], status: server.done.includes(skill) ? 'DONE' : skill === current ? 'CURRENT' : 'TODO' })),
        canDefer: current === 'SPEAKING' && server.order.filter((s) => !server.done.includes(s)).length > 1,
        speaking: speakingOpen ? { roomUrl: 'https://meet.example.com/abc-defg-hij' } : null,
      },
    }
  }
  await page.route('**/api/**', async (route) => {
    const req = route.request()
    const path = new URL(req.url()).pathname
    const [, skill, action] = /\/steps\/([A-Z]+)\/(start|draft|submit)$/.exec(path) ?? []
    if (path === '/api/auth/refresh') return route.fulfill(fail(401, 'no'))
    if (path === '/api/placement/links/resolve') {
      return route.fulfill(ok({ testId: 1, title, kind: 'IELTS', sessionName: 'Ca sáng', steps: order.map((s) => ({ skill: s, questionCount: 2, timeLimitSec: LIMIT[s] })) }))
    }
    if (path === '/api/placement/attempts') {
      server.starts.push(req.postDataJSON())
      return route.fulfill(ok({ attemptId: 7, guestToken: 'tok', live: true }, 201))
    }
    if (path === BASE) return route.fulfill(ok(state()))
    if (skill && skill !== next()) return route.fulfill(fail(409, 'placement_step_closed'))
    if (action === 'start') {
      server.started.add(skill)
      return route.fulfill(ok({ skill, deadlineAt: 'x', remainingSec: LIMIT[skill], timeLimitSec: LIMIT[skill], questions: PAPER[skill], groups: [], draft: [] }))
    }
    if (action === 'draft') return route.fulfill(ok({ remainingSec: 1700 }))
    if (action === 'submit') { server.done.push(skill); return route.fulfill(ok(state())) }
    if (path === `${BASE}/speaking`) { server.speakingCalls++; return route.fulfill(ok(speakingSet)) }
    if (path === `${BASE}/speaking/finish`) { server.done.push('SPEAKING'); return route.fulfill(ok(state())) }
    if (path === `${BASE}/speaking/defer`) {
      server.order = [...server.order.filter((s) => s !== 'SPEAKING'), 'SPEAKING']
      return route.fulfill(ok(state()))
    }
    if (path === '/api/placement/resume') return route.fulfill(ok({ attemptId: 7, guestToken: 'tok2' }))
    return route.fulfill(fail(404, 'x'))
  })
  return server
}

const fits = async (page: Page) => expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(page.viewportSize()!.width)

async function begin(page: Page) {
  await page.goto('/kiem-tra-dau-vao?link=abc123')
  await expect(page.getByRole('list', { name: 'Các phần theo thứ tự' })).toBeVisible()
  await fits(page)
  await shot(page, '1-form-link')
  await page.getByLabel('Họ và tên').fill('Nguyễn An')
  await page.getByLabel('Số điện thoại').fill('0912 345 678')
  await page.getByRole('button', { name: 'Bắt đầu' }).click()
  await expect(page).toHaveURL(/\/kiem-tra-dau-vao$/)
}

async function auto(page: Page, skill: 'LISTENING' | 'READING') {
  const title = skill === 'LISTENING' ? 'Listening' : 'Reading'
  await expect(page.getByRole('heading', { name: `Phần ${NAME[skill]}` })).toBeFocused()
  await expect(page.getByText('Đồng hồ chạy khi bạn bấm bắt đầu.')).toBeVisible()
  await fits(page)
  await shot(page, `2-cho-${skill}`)
  await page.getByRole('button', { name: 'Bắt đầu' }).click()
  await expect(page.getByRole('heading', { name: `${title} Part 1` })).toBeFocused()
  await page.getByRole('radio', { name: /Her school is close/ }).click()
  await fits(page)
  await shot(page, `3-lam-${skill}`)
  await page.reload() // tải lại không mất bài, không hỏi lại trong cùng tab
  await expect(page.getByRole('radio', { name: /Her school is close/ })).toHaveAttribute('aria-checked', 'true')
  await page.getByRole('button', { name: `Nộp ${NAME[skill]}` }).click()
  await page.getByRole('alertdialog').getByRole('button', { name: `Nộp ${NAME[skill]}` }).click()
}

async function writing(page: Page) {
  await expect(page.getByRole('heading', { name: 'Phần Viết' })).toBeFocused()
  await page.getByRole('button', { name: 'Bắt đầu' }).click()
  await page.getByRole('textbox', { name: 'Bài viết, Bài 1' }).fill('The chart shows how students travel to school.')
  await expect(page.getByText('8/150 từ')).toBeVisible()
  await fits(page)
  await shot(page, '4-viet')
  await page.getByRole('button', { name: 'Nộp Viết' }).click()
  await page.getByRole('alertdialog').getByRole('button', { name: 'Nộp Viết' }).click()
}

async function speakingDone(page: Page, label: string) {
  await expect(page.getByRole('heading', { name: 'Thi Nói' })).toBeFocused()
  await expect(page.getByRole('link', { name: 'Vào phòng' })).toHaveAttribute('target', '_blank')
  await expect(page.getByText('why you enjoyed it')).toBeVisible()
  await fits(page)
  await shot(page, '5-thi-noi')
  await page.getByRole('button', { name: label }).click()
  await page.getByRole('alertdialog').getByRole('button', { name: label }).click()
}

async function finish(page: Page, server: Awaited<ReturnType<typeof mock>>) {
  await expect(page.getByRole('heading', { name: 'Đã làm xong các phần' })).toBeFocused()
  await expect(page.getByRole('link', { name: 'Vào phòng' })).toBeVisible()
  await page.getByRole('button', { name: 'Xem lại đề Nói' }).click()
  await expect(page.getByRole('region', { name: 'Đề Nói' })).toBeVisible()
  await fits(page)
  await shot(page, '6-cho-cham')
  server.graded = true // điểm tự hiện, không tải lại
  await expect(page.getByLabel('Band tổng')).toHaveText('6.5')
  await expect(page.getByText('Phát âm rõ, trả lời trôi chảy.')).toBeVisible()
  await expect(page.getByRole('link', { name: /^Đăng (ký|nhập)$/ })).toHaveCount(0)
  await fits(page)
  await shot(page, '7-co-diem')
}

const bar = (page: Page) => page.getByRole('list', { name: 'Tiến trình bài thi' }).getByRole('listitem')

for (const [width, height] of [[1366, 850], [390, 844]]) {
  test(`thứ tự mặc định Nói → Nghe → Đọc → Viết, ${width}px`, async ({ page }) => {
    await page.setViewportSize({ width, height })
    const server = await mock(page, ['SPEAKING', 'LISTENING', 'READING', 'WRITING'])
    await begin(page)
    expect(server.starts).toMatchObject([{ linkToken: 'abc123' }])
    await expect(bar(page)).toHaveCount(4)
    await speakingDone(page, 'Đã thi xong, làm tiếp')
    await auto(page, 'LISTENING')
    await expect(page.getByText('Đã nộp Nghe. Band 6.0 · Đúng 6/8 câu')).toBeVisible()
    await auto(page, 'READING')
    await writing(page)
    await finish(page, server)
  })

  test(`thứ tự khác Đọc → Nói → Viết → Nghe, hoãn Nói, ${width}px`, async ({ page }) => {
    await page.setViewportSize({ width, height })
    const server = await mock(page, ['READING', 'SPEAKING', 'WRITING', 'LISTENING'])
    await begin(page)
    await auto(page, 'READING')
    await expect(page.getByRole('heading', { name: 'Thi Nói' })).toBeFocused()
    await page.getByRole('button', { name: 'Làm phần khác trước' }).click()
    await writing(page)
    await auto(page, 'LISTENING')
    await speakingDone(page, 'Đã thi xong')
    await finish(page, server)
  })

  test(`giáo viên lưu band lúc đang ở phần Nói, ${width}px`, async ({ page }) => {
    await page.setViewportSize({ width, height })
    const server = await mock(page, ['SPEAKING', 'LISTENING'])
    await begin(page)
    await expect(page.getByRole('region', { name: 'Đề Nói' })).toBeVisible()
    server.done.push('SPEAKING')
    await expect(page.getByRole('heading', { name: 'Phần Nghe' })).toBeFocused()
    expect(server.speakingCalls).toBe(1)
  })

  test(`nhập mã vào làm tiếp, ${width}px`, async ({ page }) => {
    await page.setViewportSize({ width, height })
    await mock(page, ['READING', 'WRITING'])
    await page.goto('/kiem-tra-dau-vao?vao-thi=1')
    await expect(page.getByRole('heading', { name: 'Vào thi bằng mã' })).toBeVisible()
    await fits(page)
    await shot(page, '8-nhap-ma')
    await page.getByLabel('Số điện thoại').fill('0912345678')
    await page.getByLabel('Mã dự thi').fill('k7mq-2wxa')
    await page.keyboard.press('Enter')
    await expect(page.getByRole('heading', { name: 'Phần Đọc' })).toBeVisible()
  })
}

// WAV thật (tông 8 kHz) để kiểm trình duyệt phát, dừng, nghe tiếp đúng chỗ.
function tone(sec: number) {
  const n = 8000 * sec
  const b = Buffer.alloc(44 + n, 128)
  b.write('RIFF', 0); b.writeUInt32LE(36 + n, 4); b.write('WAVEfmt ', 8); b.writeUInt32LE(16, 16)
  b.writeUInt16LE(1, 20); b.writeUInt16LE(1, 22); b.writeUInt32LE(8000, 24); b.writeUInt32LE(8000, 28); b.writeUInt16LE(1, 32); b.writeUInt16LE(8, 34)
  b.write('data', 36); b.writeUInt32LE(n, 40)
  return b
}

for (const [width, height] of [[1366, 850], [390, 844]]) {
  test(`ca thi nghe một lần: tự phát, tạm dừng, tải lại nghe tiếp đúng chỗ, hết là khóa (D-265), ${width}px`, async ({ page }) => {
    await page.setViewportSize({ width, height })
    const server = await mock(page, ['LISTENING'])
    // Máy chủ giả giữ vị trí như thật: chỉ tiến, hết thì khóa.
    const play = { used: 0, positionMs: 0, active: false }
    const view = () => ({ limit: 1, remaining: 1 - play.used, used: play.used, positionMs: play.active ? play.positionMs : 0, active: play.active })
    const group = { id: 4, title: 'Part 1', instruction: null, passageHtml: null, sortOrder: 1, hasAudio: true, audioDurationMs: 8000 }
    await page.route(`**${BASE}/steps/LISTENING/start`, (r) => {
      server.started.add('LISTENING')
      return r.fulfill(ok({ skill: 'LISTENING', deadlineAt: 'x', remainingSec: 1800, timeLimitSec: 1800, listenLimit: 1, groups: [group], draft: [], questions: [{ ...choice(11, 'What time does the class start?'), skill: 'LISTENING', groupId: 4 }] }))
    })
    await page.route(`**${BASE}/listening/4**`, (r) => r.fulfill(ok(view())))
    await page.route(`**${BASE}/listening/4/play`, (r) => {
      if (!play.active) {
        if (play.used >= 1) return r.fulfill(fail(403, 'play_limit_reached'))
        Object.assign(play, { used: 1, active: true, positionMs: 0 })
      }
      return r.fulfill(ok({ url: '/tone.wav', limit: 1, remaining: 0, positionMs: play.positionMs }))
    })
    await page.route(`**${BASE}/listening/4/progress`, (r) => {
      const b = r.request().postDataJSON() as { positionMs: number; ended: boolean }
      play.positionMs = Math.max(play.positionMs, b.positionMs)
      if (b.ended) play.active = false
      return r.fulfill(ok(view()))
    })
    await page.route('**/tone.wav', (r) => {
      const body = tone(8)
      const from = Number(/bytes=(\d+)/.exec(r.request().headers().range ?? '')?.[1] ?? 0)
      return r.fulfill({ status: 206, contentType: 'audio/wav', headers: { 'Accept-Ranges': 'bytes', 'Content-Range': `bytes ${from}-${body.length - 1}/${body.length}` }, body: body.subarray(from) })
    })

    await begin(page)
    await page.getByRole('button', { name: 'Bắt đầu' }).click()
    const audio = page.getByRole('region', { name: 'Audio' })
    await expect(audio.getByRole('slider')).toHaveCount(0)
    await fits(page)
    await expect(audio.getByText('Lần nghe cuối')).toBeVisible() // tự phát, không bấm gì
    await expect(audio.getByText('00:03 / 00:08')).toBeVisible()
    await audio.getByRole('button', { name: 'Tạm dừng' }).click()
    await expect.poll(() => play.positionMs).toBeGreaterThanOrEqual(3000)
    await shot(page, '8-nghe-tam-dung')
    const paused = play.positionMs
    await page.reload()
    await expect(audio.getByText('00:03 / 00:08')).toBeVisible()
    const from = Date.now()
    await audio.getByRole('button', { name: 'Tiếp tục' }).click()
    await expect(audio.getByText('Hết lượt nghe')).toBeVisible({ timeout: 8000 })
    await expect(page.getByRole('heading', { name: 'Còn 1 câu chưa làm' })).toBeVisible() // Part cuối: bảng xem lại
    expect(Date.now() - from).toBeLessThan(8000 - paused + 3000) // nghe phần còn lại, không nghe lại từ đầu
    expect(play.positionMs).toBeGreaterThanOrEqual(7500)
    await expect(audio.getByRole('button', { name: 'Nghe lại' })).toBeDisabled()
    await page.reload()
    await expect(audio.getByText('Hết lượt nghe')).toBeVisible()
    await shot(page, '9-nghe-het-luot')
  })
}
