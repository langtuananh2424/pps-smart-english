import { expect, test, type Page } from '@playwright/test'

// D-264: tô vàng, gạch chân bài đọc khi làm bài (API giả).
const ok = (body: unknown, status = 200) => ({ status, contentType: 'application/json', body: JSON.stringify(body) })
const passageHtml = '<p>A. Honeybees live in large <strong>colonies</strong> that may hold thousands of workers.</p><p>B. Each worker visits hundreds of flowers a day, and the colony stores what it collects as honey.</p><p>C. In winter the bees gather in a tight cluster and shiver to keep the queen warm.</p>'
const question = { id: 12, groupId: 5, skill: 'READING', type: 'CHOICE_ONE', prompt: 'What do bees store?', payload: null, choices: [{ id: 120, label: 'A', content: 'Honey' }, { id: 121, label: 'B', content: 'Water' }] }

async function open(page: Page, extra?: { questions: unknown[]; groups: unknown[] }) {
  let started = false
  const state = () => ({
    status: 'IN_PROGRESS', remainingSec: 0, result: null,
    live: { stage: started ? 'RUNNING' : 'READY', code: 'K7MQ2WXA', remainingSec: null, serverNow: '2026-12-26T02:00:00Z', refreshSec: 10, steps: [{ skill: 'READING', timeLimitSec: 3600, status: 'CURRENT' }], canDefer: false, speaking: null },
  })
  await page.route('**/api/**', (route) => {
    const path = new URL(route.request().url()).pathname
    if (path === '/api/placement/resume') return route.fulfill(ok({ attemptId: 7, guestToken: 'tok' }))
    if (path === '/api/placement/attempts/7') return route.fulfill(ok(state()))
    if (path.endsWith('/steps/READING/start')) {
      started = true
      return route.fulfill(ok({ skill: 'READING', deadlineAt: 'x', remainingSec: 3600, timeLimitSec: 3600, questions: extra?.questions ?? [question], groups: [{ id: 5, title: 'The life of honeybees', passageHtml }, ...(extra?.groups ?? [])], draft: [] }))
    }
    if (path.endsWith('/draft')) return route.fulfill(ok({ remainingSec: 3500 }))
    return route.fulfill({ status: 401, contentType: 'application/json', body: JSON.stringify({ error: { code: 'no', message: 'no' } }) })
  })
  await page.goto('/kiem-tra-dau-vao?vao-thi=1')
  await page.getByLabel('Số điện thoại').fill('0912345678')
  await page.getByLabel('Mã dự thi').fill('K7MQ2WXA')
  await page.keyboard.press('Enter')
  await page.getByRole('button', { name: 'Bắt đầu' }).click()
  await expect(page.getByText('Honeybees live in large')).toBeVisible()
}

const shot = async (page: Page, name: string) => { if (process.env.SHOTS) await page.screenshot({ path: `${process.env.SHOTS}/${name}.png` }) }

test('máy tính: bôi bằng chuột, chuột phải để tô và gạch chân; tải lại vẫn còn; làm bài không mất dấu', async ({ page }) => {
  await page.setViewportSize({ width: 1366, height: 850 })
  await open(page)
  await page.getByText('colonies', { exact: true }).dblclick()
  await page.getByText('colonies', { exact: true }).click({ button: 'right' })
  const bar = page.getByRole('toolbar', { name: 'Đánh dấu bài đọc' })
  await expect(bar).toBeVisible()
  await bar.getByRole('button', { name: 'Tô vàng' }).click()
  await expect(page.locator('mark')).toHaveText(['colonies'])

  // kéo chuột qua cả một đoạn dài
  const box = (await page.getByText(/^Each worker visits/).boundingBox())!
  await page.mouse.move(box.x + 1, box.y + 14)
  await page.mouse.down()
  await page.mouse.move(box.x + 260, box.y + 14, { steps: 8 })
  await page.mouse.up()
  await page.mouse.click(box.x + 80, box.y + 14, { button: 'right' })
  await shot(page, 'marks-menu-1366')
  await bar.getByRole('button', { name: 'Gạch chân' }).click()
  await expect(page.locator('mark.underline')).toHaveCount(1)
  await shot(page, 'marks-1366')

  await page.getByRole('radio', { name: /Honey/ }).click()
  await expect(page.locator('mark')).toHaveCount(2)
  await page.reload()
  await expect(page.locator('mark')).toHaveCount(2)
  await expect(page.locator('mark').first()).toHaveText('colonies')

  await page.locator('mark').first().click()
  await bar.getByRole('button', { name: 'Bỏ đánh dấu' }).click()
  await expect(page.locator('mark')).toHaveCount(1)
  await page.getByRole('button', { name: 'Xóa hết' }).click()
  await expect(page.locator('mark')).toHaveCount(0)
})

test.describe('điện thoại', () => {
  test.use({ hasTouch: true, isMobile: true, viewport: { width: 390, height: 844 } })
  test('bôi xong là hiện thanh, nằm gọn trong màn hình', async ({ page }) => {
    await open(page)
    await page.evaluate(() => window.getSelection()!.selectAllChildren(document.querySelector('[data-passage] strong')!))
    const bar = page.getByRole('toolbar', { name: 'Đánh dấu bài đọc' })
    await expect(bar).toBeVisible()
    const box = (await bar.boundingBox())!
    expect(box.x).toBeGreaterThanOrEqual(0)
    expect(box.x + box.width).toBeLessThanOrEqual(390)
    await shot(page, 'marks-menu-390')
    await bar.getByRole('button', { name: 'Tô vàng' }).tap()
    await expect(page.locator('mark')).toHaveText(['colonies'])
    expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(390)
  })
})

const blank = (id: number, slot: string) => ({ id, groupId: 6, skill: 'READING', type: 'FILL_BLANK', prompt: null, payload: { slot, maxWords: 1 }, choices: [] })
const table = {
  questions: [blank(21, 'a'), blank(22, 'b'), blank(23, 'c')],
  groups: [{
    id: 6, partId: 5, title: 'Table', instruction: 'Complete the table below.', sortOrder: 2,
    layout: {
      kind: 'TABLE', title: 'Intensive farming versus aeroponic urban farming', header: ['Farming', 'Growth', 'Selection', 'Sale'],
      rows: [['Intensive farming', '- wide range of {a} used\n- techniques pollute air', '- quality not good\n- varieties of fruit and vegetables chosen that can survive long {b}', '- {c} receive very little of overall income'], ['Aeroponic urban farming', '- no soil used', '- produce chosen because of its taste', '']],
    },
  }],
}

test('bảng rộng cuộn ngang trong khung, kéo thanh giữa đổi độ rộng và được nhớ', async ({ page }) => {
  await page.setViewportSize({ width: 1024, height: 700 })
  await open(page, table)
  const scroller = page.getByRole('group', { name: 'Bảng, cuộn ngang nếu rộng' })
  const width = () => scroller.evaluate((e) => ({ inner: e.scrollWidth, outer: e.clientWidth }))
  // Khung bìa kẹp phải ôm trọn vùng bảng, cột câu hỏi không bị đẩy rộng.
  const contained = () => scroller.evaluate((e) => {
    const board = e.closest('.pps-board')!
    const pane = board.closest('section[aria-label="Câu hỏi"] > div')!
    return e.getBoundingClientRect().right <= board.getBoundingClientRect().right && pane.scrollWidth <= pane.clientWidth
  })
  await shot(page, 'table-50')
  expect(await contained()).toBe(true)
  const before = await width()
  expect(before.inner).toBeGreaterThan(before.outer)
  await scroller.evaluate((e) => { e.scrollLeft = 9999 })
  await expect(page.getByText('receive very little of overall income')).toBeInViewport()
  await shot(page, 'table-50-scrolled')

  const bar = page.getByRole('separator', { name: 'Đổi độ rộng bài đọc' })
  const box = (await bar.boundingBox())!
  await page.mouse.move(box.x + 8, box.y + 200)
  await page.mouse.down()
  await page.mouse.move(box.x - 200, box.y + 200, { steps: 6 })
  await page.mouse.up()
  expect((await width()).outer).toBeGreaterThan(before.outer + 150)
  expect(await contained()).toBe(true)
  await shot(page, 'table-wide')
  const moved = await bar.getAttribute('aria-valuenow')
  await page.reload()
  await expect(bar).toHaveAttribute('aria-valuenow', moved!)
})
