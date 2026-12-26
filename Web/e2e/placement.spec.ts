import { expect, test, type Locator, type Page } from '@playwright/test'

const ok = (body: unknown, status = 200) => ({ status, contentType: 'application/json', body: JSON.stringify(body) })
const fail = (status: number, code: string) => ({ status, contentType: 'application/json', body: JSON.stringify({ error: { code, message: code } }) })

test.use({ viewport: process.env.SHOTS && process.env.VW ? { width: Number(process.env.VW), height: 844 } : { width: 1280, height: 720 } })

// Chụp ảnh khi đặt SHOTS=<thư mục> (kiểm giao diện thủ công); bình thường bỏ qua.
async function shot(page: Page, name: string) {
  if (!process.env.SHOTS) return
  await page.waitForTimeout(500) // chờ hết hiệu ứng chuyển màu
  await page.screenshot({ path: `${process.env.SHOTS}/${name}-${page.viewportSize()?.width}.png`, fullPage: true })
}

const questions = [
  { id: 11, skill: 'READING', type: 'CHOICE_ONE', prompt: 'Đọc đoạn văn rồi chọn đáp án đúng.\n\nMai usually walks to school because it is only ten minutes from her house.\n\nWhy does Mai usually walk?', payload: null,
    choices: [{ id: 1, label: 'A', content: 'She likes the rain' }, { id: 2, label: 'B', content: 'Her school is close' }, { id: 3, label: 'C', content: 'Her father is busy' }] },
  { id: 12, skill: 'GRAMMAR', type: 'GAP_FILL', prompt: 'Điền dạng đúng của động từ trong ngoặc.',
    payload: { text: 'She suggested {b1} (go) by taxi.', gaps: [{ id: 'b1', mode: 'TYPE', label: 'Dạng động từ sau suggest' }] }, choices: [] },
]
const started = (guest: boolean) => ({ attemptId: 7, live: false, ...(guest ? { guestToken: 'tok-guest' } : {}), title: 'Kiểm tra đầu vào (đề mẫu)', startedAt: 'x', deadlineAt: 'y', timeLimitSec: 900, remainingSec: 900, questions })
const tests = [{ id: 12, kind: 'IELTS', title: 'Kiểm tra đầu vào (đề mẫu)', questionCount: 2, timeLimitSec: 900, questionsBySkill: { READING: 1, GRAMMAR: 1 } }]
const result = (attemptId: number, band: number) => ({
  attemptId, testId: 12, testTitle: tests[0].title, kind: 'IELTS', submittedAt: '2026-11-18T01:00:00Z', overallBand: band,
  skills: { READING: { correct: 3, total: 4, percent: 75, band: 5 }, GRAMMAR: { correct: 1.5, total: 4, percent: 37.5, band: 3 } },
  recommendedCourse: { courseId: 3, slug: 'pre-ielts', title: 'Pre IELTS' },
})

const guestResult = { ...result(7, 4.5), recommendedCourse: null }

// Điền form họ tên, số điện thoại (D-262); học viên đã có sẵn họ tên.
async function fillContact(page: Page) {
  const name = page.getByLabel('Họ và tên')
  if (!(await name.inputValue())) await name.fill('Nguyễn An')
  await page.getByLabel('Số điện thoại').fill('0912 345 678')
}

interface Opts { loggedIn: boolean; old?: boolean; single?: boolean }
async function mockPlacement(page: Page, opts: Opts) {
  const sent = { starts: [] as unknown[], drafts: [] as unknown[], submits: [] as unknown[], reads: [] as (string | null)[], tokens: [] as (string | null)[] }
  await page.route('**/api/**', async (route) => {
    const req = route.request()
    const { pathname } = new URL(req.url())
    if (pathname === '/api/auth/refresh') return route.fulfill(opts.loggedIn ? ok({ accessToken: 't', expiresIn: 900, user: { id: 1, displayName: 'Lan', role: 'STUDENT' } }) : fail(401, 'no'))
    if (pathname === '/api/me/placement') return route.fulfill(ok({ result: opts.old ? result(2, 3) : null, results: opts.old ? [result(2, 3)] : [] }))
    if (pathname === '/api/placement/tests') return route.fulfill(ok(opts.single ? tests : [...tests, { ...tests[0], id: 13, title: 'Đề mẫu số 2' }]))
    if (pathname === '/api/placement/attempts') { sent.starts.push(req.postDataJSON()); return route.fulfill(ok(started(!opts.loggedIn), 201)) }
    if (pathname === '/api/placement/attempts/7/draft') { sent.drafts.push(req.postDataJSON()); return route.fulfill(ok({ remainingSec: 850 })) }
    if (pathname === '/api/placement/attempts/7/submit') {
      sent.submits.push(req.postDataJSON())
      sent.tokens.push(req.headers()['x-placement-token'] ?? null)
      return route.fulfill(ok({ submitted: true, result: opts.loggedIn ? result(7, 4.5) : guestResult }))
    }
    if (pathname === '/api/placement/attempts/7') { sent.reads.push(req.headers()['x-placement-token'] ?? null); return route.fulfill(ok({ status: 'SUBMITTED', remainingSec: 0, result: guestResult })) }
    return route.fulfill(fail(404, 'x'))
  })
  return sent
}

async function chooseTest(page: Page) {
  await expect(page.getByRole('button', { name: /CEFR.*Chưa có đề/ })).toBeDisabled()
  await page.getByRole('link', { name: /IELTS/ }).click()
  await expect(page).toHaveURL(/\?dang=ielts$/)
  await page.getByRole('link', { name: /Kiểm tra đầu vào \(đề mẫu\)/ }).click()
  await expect(page).toHaveURL(/\?dang=ielts&de=12$/)
}

const noAccountLinks = (page: Page) => expect(page.getByRole('link', { name: /^Đăng (ký|nhập)$/ })).toHaveCount(0)

async function doTest(page: Page) {
  await page.getByRole('radio', { name: /Her school is close/ }).click()
  await shot(page, '3-lam-bai-mcq')
  await page.getByRole('button', { name: 'Sang Grammar Part 1' }).click()
  await page.getByRole('button', { name: 'Bắt đầu Grammar' }).click()
  await page.getByLabel('Dạng động từ sau suggest').fill('going')
  await shot(page, '4-lam-bai-dien-tu')
  await page.getByRole('button', { name: 'Nộp bài' }).click()
  await shot(page, '5-xac-nhan')
  await page.getByRole('alertdialog').getByRole('button', { name: 'Nộp bài' }).click()
}

for (const [width, height] of [[1366, 850], [390, 844]]) {
  test(`khách ${width}px: một đề, nhập tên và số, làm bài, thấy điểm ngay không cần đăng nhập`, async ({ page }) => {
    await page.setViewportSize({ width, height })
    const sent = await mockPlacement(page, { loggedIn: false, single: true })
    await page.goto('/kiem-tra-dau-vao') // công khai, không bị chuyển sang đăng nhập
    await expect(page.getByText('Không tạm dừng được')).toBeVisible()
    await expect(page.getByRole('link', { name: 'Quay lại' })).toHaveCount(0)
    await page.getByRole('button', { name: 'Bắt đầu' }).click()
    await expect(page.getByText('Số di động không hợp lệ')).toBeVisible()
    await shot(page, '1-gioi-thieu-loi')
    await page.reload()
    await noAccountLinks(page)
    await shot(page, '1-gioi-thieu-khach')
    expect(sent.starts).toHaveLength(0)
    await fillContact(page)
    await page.getByRole('button', { name: 'Bắt đầu' }).click()
    await expect(page.getByRole('heading', { name: 'Reading Part 1' })).toBeVisible()
    await expect(page.getByRole('button', { name: 'Tạm dừng' })).toHaveCount(0)
    await shot(page, '2-lam-bai-bat-dau')

    // Tải lại trang giữa chừng: lượt khách vẫn tiếp tục được nhờ localStorage.
    await page.getByRole('radio', { name: /Her school is close/ }).click()
    await page.reload()
    await page.getByRole('button', { name: 'Tiếp tục bài đang làm' }).click()
    await expect(page.getByRole('radio', { name: /Her school is close/ })).toHaveAttribute('aria-checked', 'true')
    expect(sent.starts).toEqual([{ testId: 12, fullName: 'Nguyễn An', phone: '0912345678' }])

    await doTest(page)
    await expect(page.getByLabel('Band tổng')).toHaveText('4.5')
    await expect(page.getByText('Đúng 3/4 câu · 75%')).toBeVisible()
    await expect(page.getByText('KHÓA GỢI Ý')).toHaveCount(0)
    await expect(page.locator('main').getByRole('link', { name: /Đăng|Mua|khóa/ })).toHaveCount(0)
    await expect(page.getByRole('link', { name: 'Làm lại' })).toBeVisible()
    expect(sent.tokens).toEqual(['tok-guest'])
    expect(await page.evaluate(() => localStorage.length)).toBe(0)
    expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(width)
    await noAccountLinks(page)
    await shot(page, '6-ket-qua-khach')

    await page.reload()
    await expect(page.getByLabel('Band tổng')).toHaveText('4.5')
    expect(sent.reads).toEqual(['tok-guest'])
  })
}

test('khách: hai đề thì chọn dạng rồi chọn đề', async ({ page }) => {
  await mockPlacement(page, { loggedIn: false })
  await page.goto('/kiem-tra-dau-vao')
  await chooseTest(page)
  await page.goBack()
  await expect(page.getByRole('heading', { name: 'Chọn đề IELTS' })).toBeVisible()
  await page.goBack()
  await expect(page.getByRole('heading', { name: 'Chọn dạng đề' })).toBeVisible()
  await chooseTest(page)
  await expect(page.getByText('Không tạm dừng được')).toBeVisible() // thẻ giới thiệu đã vẽ xong
  const left = async (l: Locator) => Math.round((await l.boundingBox())!.x)
  // Nút Quay lại thẳng mép trái với thẻ giới thiệu; luồng này không có nút đăng ký, đăng nhập.
  expect(await left(page.getByRole('link', { name: 'Quay lại' }))).toBe(await left(page.locator('main section')))
  await noAccountLinks(page)
})

test('học viên: thấy kết quả cũ, làm lại, nhận kết quả ngay; mất mạng vẫn làm tiếp', async ({ page, context }) => {
  const sent = await mockPlacement(page, { loggedIn: true, old: true })
  await page.goto('/kiem-tra-dau-vao')
  await chooseTest(page)
  await expect(page.getByLabel('Band tổng')).toHaveText('3.0')
  const x = async (l: Locator) => Math.round((await l.boundingBox())!.x)
  expect(await x(page.getByRole('link', { name: 'Quay lại' }))).toBe(await x(page.locator('main section').first()))
  await shot(page, '1-gioi-thieu-hoc-vien')
  await fillContact(page)
  await page.getByRole('button', { name: 'Làm lại' }).click()
  await expect(page.getByRole('heading', { name: 'Reading Part 1' })).toBeVisible()

  await context.setOffline(true)
  await page.getByRole('radio', { name: /Her school is close/ }).click()
  await expect(page.getByText('Đang lưu trên máy, sẽ gửi khi có mạng. Bạn vẫn làm bài tiếp được.')).toBeVisible({ timeout: 6000 })
  await shot(page, '2b-mat-mang')
  expect(sent.drafts).toHaveLength(0)
  await context.setOffline(false)
  await expect.poll(() => sent.drafts.length, { timeout: 15_000 }).toBeGreaterThan(0)

  await doTest(page)
  await expect(page.getByLabel('Band tổng')).toHaveText('4.5')
  await shot(page, '7-ket-qua-hoc-vien')
  expect(sent.submits).toHaveLength(1)
  expect(await page.evaluate(() => localStorage.length)).toBe(0)
})

// D-261: đề Nghe và Đọc có phiếu, bảng, đoạn ngắn, bài dài.
const gap = (id: number, groupId: number) => ({ id, skill: 'LISTENING', groupId, type: 'GAP_FILL', prompt: '', payload: { slot: `q${id}` }, choices: [] })
const pick = (id: number, groupId: number, prompt: string, options: string[]) => ({ id, skill: 'READING', groupId, type: 'CHOICE_ONE', prompt, payload: null, choices: options.map((content, i) => ({ id: id * 10 + i, label: 'ABC'[i], content })) })
const trueFalse = (id: number, prompt: string) => ({ id, skill: 'READING', groupId: 7, type: 'TRUE_FALSE', variant: 'TFNG', prompt, payload: null, choices: [] })
const group = (id: number, extra: object) => ({ id, title: null, instruction: null, passageHtml: null, sortOrder: id, hasAudio: false, audioDurationMs: null, ...extra })
const audio = { hasAudio: true, audioDurationMs: 270_000, audioUrl: 'http://localhost:4173/fake.wav' }
const formRows = [
  { label: 'Call taken by', value: 'Ben' }, { label: 'Name', slot: 'q1' }, { label: 'Telephone', slot: 'q2' }, { label: 'Heard about us from', slot: 'q3' },
  { label: 'Type of accommodation', slot: 'q4' }, { label: 'Preferred location', value: 'Wants to be close to {q5}' }, { label: 'Price', value: 'maximum £{q6} per person, including {q7}' },
]
const paragraph = 'Ten years ago, the roof of the Harbour Street car park was an empty square of grey concrete. Today it is covered with tomato plants, herbs and fruit trees. The change began when a group of neighbours asked the city if they could grow food there.'
const full = {
  attemptId: 7, guestToken: 'tok-guest', title: 'Đề Nghe và Đọc (mẫu)', startedAt: 'x', deadlineAt: 'y', timeLimitSec: 2400, remainingSec: 2052,
  questions: [
    ...[1, 2, 3, 4, 5, 6, 7].map((n) => gap(n, 1)), ...[8, 9, 10, 11].map((n) => gap(n, 2)),
    pick(12, 4, 'What does the advertisement say?', ['All the furniture is in perfect condition.', 'The buyer must pick up the furniture.', 'The chairs can be bought separately.']),
    pick(13, 5, 'Why did Leo write this message?', ['to cancel the practice', 'to change the time and place', 'to ask Sam to book the hall']),
    pick(14, 6, 'What should visitors do?', ['Keep their bags with them.', 'Study at the front desk.', 'Hand in their bags first.']),
    trueFalse(15, 'The garden was started by people who lived nearby.'), trueFalse(16, 'Vegetables are sold to local restaurants.'), trueFalse(17, 'Volunteers must have gardening experience.'), trueFalse(18, 'Rainwater is used to water the plants.'),
  ],
  groups: [
    group(1, { ...audio, instruction: 'Complete the form. Write one word and/or a number for each answer.', layout: { kind: 'FORM', title: 'Good Moves Accommodation Agency', rows: formRows } }),
    group(2, { ...audio, instruction: 'Complete the table. Write one word for each answer.', layout: { kind: 'TABLE', title: 'Weekend classes', header: ['Class', 'Place', 'Other comments'], rows: [
      ['Pottery', 'Mill Lane, behind the library', '- Small groups\n- Bring an old {q8} to wear'], ['Photography', 'Next to the {q9}', '- Friendly teacher\n- Students can borrow a {q10}'], ['{q11}', 'Town hall, first floor', 'Starts in May'],
    ] } }),
    group(3, { instruction: 'Read each text and choose the correct answer, A, B or C.' }),
    group(4, { partId: 3, layout: { kind: 'CARD', style: 'AD', title: 'For sale', html: '<p>Garden table and four chairs</p><p>One chair needs a new leg</p><p>£40, collect this weekend only</p>' } }),
    group(5, { partId: 3, layout: { kind: 'CARD', style: 'MESSAGE', title: 'Leo', html: '<p>Hi Sam,</p><p>Practice is now at 5, not 4. The sports hall is closed, so meet us at the park.</p>' } }),
    group(6, { partId: 3, layout: { kind: 'CARD', style: 'SIGN', title: 'Library', html: '<p>Please leave bags at the front desk before entering the study area.</p>' } }),
    group(7, { title: 'The rooftop garden', instruction: 'Do the statements agree with the passage?', passageHtml: `<p>${paragraph}</p>`.repeat(6) }),
  ],
}
// WAV rỗng 1 giây, 8 kHz, đủ để trình duyệt phát.
const wav = () => {
  const b = Buffer.alloc(44 + 8000, 128)
  b.write('RIFF', 0); b.writeUInt32LE(36 + 8000, 4); b.write('WAVEfmt ', 8); b.writeUInt32LE(16, 16); b.writeUInt16LE(1, 20); b.writeUInt16LE(1, 22)
  b.writeUInt32LE(8000, 24); b.writeUInt32LE(8000, 28); b.writeUInt16LE(1, 32); b.writeUInt16LE(8, 34); b.write('data', 36); b.writeUInt32LE(8000, 40)
  return b
}

for (const [width, height] of [[1366, 850], [390, 844]]) {
  test.describe(`${width}px`, () => {
    test.use({ viewport: { width, height } })
    test('làm trọn đề Nghe và Đọc, mất mạng giữa chừng', async ({ page, context }) => {
      const phone = width < 768
      const sent = await mockPlacement(page, { loggedIn: false })
      await page.route('**/api/placement/attempts', (r) => r.fulfill(ok(full, 201)))
      await page.route('**/fake.wav', (r) => r.fulfill({ status: 200, contentType: 'audio/wav', body: wav() }))
      await page.goto('/kiem-tra-dau-vao?dang=ielts&de=12')
      await fillContact(page)
      await page.getByRole('button', { name: 'Bắt đầu' }).click()

      // Phiếu: Enter sang ô kế, bấm số để cuộn tới, đánh dấu.
      await expect(page.getByRole('heading', { name: 'Listening Part 1' })).toBeVisible()
      await page.getByRole('button', { name: 'Phát', exact: true }).click()
      await page.getByRole('textbox', { name: 'Câu 1', exact: true }).fill('Anna')
      await page.keyboard.press('Enter')
      await expect(page.getByRole('textbox', { name: 'Câu 2', exact: true })).toBeFocused()
      await page.keyboard.type('0123')
      await page.getByRole('button', { name: 'Đánh dấu' }).click()
      await shot(page, 'p1-phieu')

      await page.getByRole('button', { name: 'Sang Listening Part 2' }).click()
      await context.setOffline(true)
      await page.getByRole('textbox', { name: 'Câu 8', exact: true }).fill('apron')
      await expect(page.getByText('Đang lưu trên máy, sẽ gửi khi có mạng. Bạn vẫn làm bài tiếp được.')).toBeVisible({ timeout: 6000 })
      if (phone) {
        await expect(page.getByRole('table')).toHaveCount(0)
        await shot(page, 'p2-bang-the')
        await page.getByRole('button', { name: 'Xem dạng bảng' }).click()
        await expect(page.getByRole('textbox', { name: 'Câu 8', exact: true })).toHaveValue('apron')
      }
      await expect(page.getByRole('table')).toBeVisible()
      await shot(page, 'p2-bang')
      await context.setOffline(false)
      await expect.poll(() => sent.drafts.length, { timeout: 15_000 }).toBeGreaterThan(0)

      await page.getByRole('button', { name: 'Sang Reading Part 1' }).click()
      await shot(page, 'p3-chuyen-ky-nang')
      await page.getByRole('button', { name: 'Bắt đầu Reading' }).click()
      await page.getByRole('radio', { name: /change the time and place/ }).click()
      await shot(page, 'p4-doan-ngan')

      await page.getByRole('button', { name: 'Sang Reading Part 2' }).click()
      const statement = page.getByRole('article', { name: 'Câu 15' })
      await statement.getByRole('radio', { name: /True/ }).click()
      if (phone) {
        const handle = page.getByRole('button', { name: 'Kéo hoặc bấm để đổi cỡ khung câu hỏi' })
        const sheet = page.getByRole('region', { name: 'Câu hỏi', exact: true })
        const before = (await sheet.boundingBox())!.height
        expect((await handle.boundingBox())!.height).toBeGreaterThanOrEqual(44)
        await shot(page, 'p5-bai-dai')
        await handle.click()
        await expect(handle).toHaveAttribute('aria-expanded', 'true')
        expect((await sheet.boundingBox())!.height).toBeGreaterThan(before + 100)
        await handle.press('Enter')
        await expect(handle).toHaveAttribute('aria-expanded', 'false')
        // Kéo tay nắm lên: khung cao thêm, không tính là bấm.
        const at = (await handle.boundingBox())!
        await page.mouse.move(at.x + at.width / 2, at.y + 22)
        await page.mouse.down()
        await page.mouse.move(at.x + at.width / 2, at.y - 100, { steps: 5 })
        await page.mouse.up()
        expect((await sheet.boundingBox())!.height).toBeGreaterThan(before + 90)
      } else await shot(page, 'p5-bai-dai')

      // Không trang nào tràn ngang, thanh dưới luôn nằm trong màn.
      expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBe(width)
      await page.getByRole('button', { name: 'Xem lại và nộp' }).click()
      const review = page.getByRole('alertdialog')
      await shot(page, 'p6-xem-lai')
      await review.getByRole('button', { name: 'Câu 2, đã đánh dấu' }).click()
      await expect(page.getByRole('textbox', { name: 'Câu 2', exact: true })).toHaveValue('0123')
      await page.getByRole('button', { name: 'Nộp bài' }).click()
      await review.getByRole('button', { name: 'Vẫn nộp' }).click()
      await expect(page.getByLabel('Band tổng')).toBeVisible()
      expect(sent.submits).toHaveLength(1)
    })
  })
}
