import { expect, test, type Page } from '@playwright/test'

// Tester D-261: tương phản ba màu kỹ năng (kể cả theme tối), bàn phím, focus trong hộp thoại, hết giờ, XSS ở bố cục. API giả.
const ok = (body: unknown, status = 200) => ({ status, contentType: 'application/json', body: JSON.stringify(body) })
const pick = (id: number, skill: string, groupId?: number) => ({ id, skill, groupId, type: 'CHOICE_ONE', prompt: `She ___ to school number ${id}.`, choices: ['goes', 'going', 'gone'].map((content, i) => ({ id: id * 10 + i, label: 'ABC'[i], content })) })
const g = (id: number, extra: object) => ({ id, title: `Nhóm ${id}`, sortOrder: id, hasAudio: false, ...extra })
const started = (remainingSec: number) => ({
  attemptId: 7, guestToken: 'tok', title: 'Đề mẫu', startedAt: 'x', deadlineAt: 'y', timeLimitSec: 900, remainingSec,
  questions: [
    { id: 1, skill: 'LISTENING', groupId: 1, type: 'GAP_FILL', prompt: '', payload: { slot: 'a' }, choices: [] },
    { id: 2, skill: 'LISTENING', groupId: 1, type: 'GAP_FILL', prompt: '', payload: { slot: 'b' }, choices: [] },
    pick(3, 'READING', 3), pick(4, 'READING', 4), pick(5, 'GRAMMAR'), pick(6, 'GRAMMAR'),
    { id: 7, skill: 'GRAMMAR', type: 'TRUE_FALSE', prompt: 'Water is wet.', choices: [] },
    { id: 8, skill: 'GRAMMAR', type: 'GAP_FILL', prompt: 'Điền từ.', payload: { text: 'She {b1} tea.', gaps: [{ id: 'b1', mode: 'TYPE', label: 'Động từ' }] }, choices: [] },
  ],
  groups: [
    g(1, { instruction: 'Complete the form.', layout: { kind: 'FORM', title: 'Phiếu', rows: [{ label: 'Name', slot: 'a' }, { label: 'Near', value: '<img src=x onerror="window.__xss=1"> {b}' }] } }),
    g(2, { title: 'Đoạn đọc', passageHtml: `<p>${'Bài đọc dài. '.repeat(80)}</p>` }),
    g(3, { partId: 2, layout: { kind: 'CARD', style: 'PLAIN', title: '<b onclick=1>Note</b>', html: '<p>Đoạn thường</p>' } }),
    g(4, { partId: 2, layout: { kind: 'CARD', style: 'SIGN', title: 'Library', html: '<p>Leave bags here</p>' } }),
  ],
})

// Bộ "Tập trung (Tối dịu)" trong Cài đặt giao diện.
const DARK = { presetId: 'dark-calm', colors: { bgPage: '#11151d', bgSurface: '#1a202c', bgSubtle: '#242b38', border: '#2d3748', ink: '#f1f5f9', inkSecondary: '#94a3b8', brand: '#fb923c', brandStrong: '#ea580c', brandSoft: '#2b211a' } }

async function open(page: Page, dark = false, remainingSec = 800) {
  const submits: unknown[] = []
  if (dark) await page.addInitScript((v) => localStorage.setItem('pps-ui-settings-v1', JSON.stringify(v)), DARK)
  await page.route('**/api/**', async (route) => {
    const { pathname } = new URL(route.request().url())
    if (pathname === '/api/placement/tests') return route.fulfill(ok([{ id: 12, kind: 'IELTS', title: 'Đề mẫu', questionCount: 8, timeLimitSec: 900, questionsBySkill: { READING: 2 } }]))
    if (pathname === '/api/placement/attempts') return route.fulfill(ok(started(remainingSec), 201))
    if (pathname.endsWith('/draft')) return route.fulfill(ok({ remainingSec }))
    if (pathname.endsWith('/submit')) { submits.push(route.request().postDataJSON()); return route.fulfill(ok({ submitted: true, result: { attemptId: 7, testId: 12, testTitle: 'Đề mẫu', kind: 'IELTS', submittedAt: 'x', overallBand: 4.5, overallLevel: null, skills: {}, recommendedCourse: null } })) }
    return route.fulfill({ status: 401, contentType: 'application/json', body: '{"error":{"code":"no","message":"no"}}' })
  })
  await page.goto('/kiem-tra-dau-vao?dang=ielts&de=12')
  await page.getByLabel('Họ và tên').fill('Nguyễn An')
  await page.getByLabel('Số điện thoại').fill('0912345678')
  await page.getByRole('button', { name: 'Bắt đầu' }).click()
  await expect(page.getByRole('heading', { name: 'Listening Part 1' })).toBeVisible()
  return submits
}

// Tương phản WCAG của mọi chữ đang thấy trong khung làm bài: nền lấy màu đặc gần nhất phía trên phần tử.
// Bỏ qua nút chính cam chữ trắng: màu chung của cả ứng dụng, không thuộc thay đổi này.
const lowContrast = (page: Page) => page.evaluate(() => {
  const rgba = (s: string) => { const m = s.match(/[\d.]+/g)!.map(Number); return [m[0], m[1], m[2], m[3] ?? 1] }
  const over = (a: number[], b: number[]) => [0, 1, 2].map((i) => a[i] * a[3] + b[i] * (1 - a[3])).concat(1)
  const lum = (c: number[]) => { const f = c.slice(0, 3).map((v) => { const x = v / 255; return x <= 0.03928 ? x / 12.92 : ((x + 0.055) / 1.055) ** 2.4 }); return 0.2126 * f[0] + 0.7152 * f[1] + 0.0722 * f[2] }
  const bgOf = (el: Element | null): number[] => {
    if (!el) return [255, 255, 255, 1]
    const c = rgba(getComputedStyle(el).backgroundColor)
    return c[3] === 1 ? c : over(c, bgOf(el.parentElement))
  }
  const bad: string[] = []
  const walk = document.createTreeWalker(document.querySelector('.pps-place')!, NodeFilter.SHOW_TEXT)
  while (walk.nextNode()) {
    const el = walk.currentNode.parentElement!
    const text = walk.currentNode.textContent!.trim()
    const box = el.getBoundingClientRect()
    const cs = getComputedStyle(el)
    if (!text || !box.width || !box.height || cs.visibility === 'hidden' || el.closest('.sr-only, [disabled], .shadow-edge-primary')) continue
    const bg = bgOf(el)
    const [x, y] = [lum(over(rgba(cs.color), bg)), lum(bg)].sort((a, b) => b - a)
    const ratio = (x + 0.05) / (y + 0.05)
    const size = parseFloat(cs.fontSize)
    const need = size >= 24 || (size >= 18.66 && Number(cs.fontWeight) >= 700) ? 3 : 4.5
    if (ratio < need) bad.push(`${ratio.toFixed(2)} "${text.slice(0, 30)}" ${size}px ${cs.color}`)
  }
  return [...new Set(bad)]
})

const shot = async (page: Page, name: string) => { if (process.env.SHOTS) { await page.waitForTimeout(500); await page.screenshot({ path: `${process.env.SHOTS}/${name}.png` }) } }

for (const dark of [false, true]) {
  for (const width of [1366, 390]) {
    test(`tương phản đủ 4,5:1 ở mọi kỹ năng (theme ${dark ? 'tối' : 'sáng'}, ${width}px)`, async ({ page }) => {
      await page.setViewportSize({ width, height: 844 })
      await open(page, dark)
      const tag = `td-${dark ? 'toi' : 'sang'}-${width}`
      const low: Record<string, string[]> = {}
      await page.getByRole('textbox', { name: 'Câu 1', exact: true }).fill('Anna')
      await page.waitForTimeout(500)
      low.listening = await lowContrast(page)
      await shot(page, `${tag}-listening`)
      await page.getByRole('button', { name: 'Reading 1' }).click()
      await page.waitForTimeout(500)
      low.intro = await lowContrast(page)
      await shot(page, `${tag}-intro`)
      await page.getByRole('button', { name: 'Bắt đầu Reading' }).click()
      await page.getByRole('radio', { name: /going/ }).first().click()
      await page.mouse.move(0, 0)
      await page.waitForTimeout(500)
      low.reading = await lowContrast(page)
      await shot(page, `${tag}-reading`)
      await page.getByRole('button', { name: 'Grammar 1' }).click()
      await page.getByRole('button', { name: 'Bắt đầu Grammar' }).click()
      await page.getByRole('radio', { name: /goes/ }).first().click()
      await page.getByRole('radio', { name: 'True' }).click()
      await page.mouse.move(0, 0)
      await page.waitForTimeout(500)
      low.grammar = await lowContrast(page)
      await shot(page, `${tag}-grammar`)
      await page.getByRole('button', { name: 'Nộp bài' }).click()
      await page.waitForTimeout(500)
      low.review = await lowContrast(page)
      await shot(page, `${tag}-review`)
      expect(low).toEqual({ listening: [], intro: [], reading: [], grammar: [], review: [] })
    })
  }
}

test('chữ trong phiếu và tiêu đề thẻ không thành HTML', async ({ page }) => {
  await open(page)
  await expect(page.getByText('<img src=x onerror="window.__xss=1">')).toBeVisible()
  await page.getByRole('button', { name: 'Reading 1' }).click()
  await page.getByRole('button', { name: 'Bắt đầu Reading' }).click()
  await expect(page.getByRole('heading', { name: '<b onclick=1>Note</b>' })).toBeVisible()
  expect(await page.evaluate(() => (window as unknown as { __xss?: number }).__xss)).toBeUndefined()
})

test('chỉ dùng bàn phím: làm bài, đổi kỹ năng, Tab bị giữ trong hộp thoại, nộp', async ({ page }) => {
  const submits = await open(page)
  await page.getByRole('textbox', { name: 'Câu 1', exact: true }).focus()
  await page.keyboard.type('Anna')
  await page.keyboard.press('Enter')
  await page.keyboard.type('bank')
  await page.keyboard.press('Enter')
  await expect(page.getByRole('button', { name: 'Sang Reading Part 1' })).toBeFocused()
  await page.keyboard.press('Enter')
  const inDialog = () => page.evaluate(() => !!document.activeElement?.closest('[role="dialog"], [role="alertdialog"]'))
  for (let i = 0; i < 4; i++) { expect(await inDialog()).toBe(true); await page.keyboard.press('Tab') }
  await page.keyboard.press('Enter')
  await expect(page.getByRole('heading', { name: 'Reading Part 1' })).toBeVisible()
  await page.keyboard.press('b')
  await expect(page.getByRole('article', { name: 'Câu 3' }).getByRole('radio', { name: /going/ })).toHaveAttribute('aria-checked', 'true')
  await page.keyboard.press('ArrowRight')
  await page.keyboard.press('1')
  await expect(page.getByRole('article', { name: 'Câu 4' }).getByRole('radio', { name: /goes/ })).toHaveAttribute('aria-checked', 'true')
  await page.keyboard.press('ArrowRight') // sang Grammar: thẻ giới thiệu
  await expect(page.getByRole('dialog')).toBeVisible()
  await page.keyboard.press('Enter')
  await expect(page.getByRole('heading', { name: 'Grammar Part 1' })).toBeVisible()
  await page.getByRole('button', { name: 'Nộp bài' }).press('Enter')
  for (let i = 0; i < 12; i++) { expect(await inDialog()).toBe(true); await page.keyboard.press('Shift+Tab') }
  await page.getByRole('button', { name: 'Vẫn nộp' }).press('Enter')
  await expect.poll(() => submits.length).toBe(1)
})

test('điện thoại: vùng chạm chính cao từ 44px, không tràn ngang', async ({ page }) => {
  await page.setViewportSize({ width: 320, height: 640 })
  await open(page)
  await page.getByRole('button', { name: 'Reading 1' }).click()
  await page.getByRole('button', { name: 'Bắt đầu Reading' }).click()
  const small = await page.evaluate(() => [...document.querySelectorAll('.pps-place button, .pps-place [role="radio"]')].map((b) => ({ h: b.getBoundingClientRect().height, n: b.getAttribute('aria-label') ?? b.textContent })).filter((b) => b.h > 0 && b.h < 43.5))
  expect(small).toEqual([])
  expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(320)
  const submit = (await page.getByRole('button', { name: 'Nộp bài' }).boundingBox())!
  expect(submit.x + submit.width).toBeLessThanOrEqual(320)
})

test('xoay máy khi đang gõ dở không mất chữ', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 })
  await open(page)
  await page.getByRole('textbox', { name: 'Câu 2', exact: true }).fill('dở dang')
  await page.setViewportSize({ width: 844, height: 390 })
  await expect(page.getByRole('textbox', { name: 'Câu 2', exact: true })).toHaveValue('dở dang')
})
