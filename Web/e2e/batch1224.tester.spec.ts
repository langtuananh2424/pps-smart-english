import { expect, test, type Page } from '@playwright/test'

// Đợt 24/12: học thẻ từ, học bài theo bước, chọn khóa tặng, soạn bước, soạn thẻ ở 360px và 1280px với chữ dài.
// Đặt B1224_SHOTS=<thư mục> để lưu ảnh.
const shots = process.env.B1224_SHOTS
const viewports = [{ name: '360', width: 360, height: 740 }, { name: '1280', width: 1280, height: 800 }]
const ok = (body: unknown, status = 200) => ({ status, contentType: 'application/json', body: JSON.stringify(body) })
const long = 'Pneumonoultramicroscopicsilicovolcanoconiosis'
const card = (id: number, word: string, extra = {}) => ({ id, word, partOfSpeech: 'noun', pronunciation: '/ˈæp.əl/', audioAssetId: null, meaning: 'quả táo', example: 'I eat an apple every day.', imageAssetId: null, audioUrl: null, imageUrl: null, ...extra })
const cards = [card(1, 'apple'), card(2, long, { meaning: 'Bệnh bụi phổi do hít phải bụi silic rất mịn từ núi lửa. '.repeat(6), example: long.repeat(2) })]
const q = (id: string, kind: string, prompt: string, options: [string, string][] = []) => ({ id, kind, prompt, options: options.map(([i, text]) => ({ id: i, text })), requiresAudio: false })
const step = (id: number, type: string, content: object) => ({ id, type, version: 0, content, state: { passed: false, questions: {} } })
const steps = {
  lessonId: 103, version: 1, estimatedMinutes: 10, objective: 'Dùng đúng thì hiện tại đơn. ' + long, completed: false,
  steps: [
    step(1, 'SCENARIO', { title: 'Ở sân bay', lines: [{ text: 'Where are you going today, my dear friend?', translation: 'Bạn đi đâu?', vocabulary: [{ id: 'going', text: 'đi' }] }], questions: [q('a', 'CHOICE_ONE', 'Người nói hỏi gì?', [['x', 'Điểm đến ' + long], ['y', 'Tên']])] }),
    step(2, 'PATTERN_HUNT', { tokens: 'She goes to school every day and he plays football'.split(' ').map((t, i) => ({ id: 't' + i, text: t })), questions: [q('b', 'SELECT_TOKENS', 'Chạm vào động từ')] }),
    step(3, 'GROUP_SORT', { groups: [{ id: 'g1', text: 'Thêm s' }, { id: 'g2', text: 'Thêm es' }], questions: [q('c', 'GROUP_SORT', 'watch')] }),
    step(4, 'RULE', { examples: [{ subject: 'She', sentence: 'She goes home.', example: 'goes' }], table: [[{ text: 'Chủ ngữ' }, { text: 'Động từ' }, { text: 'Ví dụ rất dài để thử tràn' }], [{ text: 'I' }, { questionId: 'd' }, { text: long }]], questions: [q('d', 'FILL_BLANK', 'Ô trống')] }),
    step(5, 'ERROR_CORRECTION', { questions: [q('e', 'ERROR_CORRECTION', 'Tìm lỗi', [['w1', 'She'], ['w2', 'go'], ['w3', 'home']])] }),
    step(6, 'QUICK_PRACTICE', { questions: [q('f', 'ORDERING', 'Xếp câu', [['o1', 'home'], ['o2', 'goes'], ['o3', 'She']])] }),
    step(7, 'REAL_USE', { questions: [q('h', 'PERSONAL', 'Viết về bạn')] }),
    step(8, 'BILINGUAL_READING', { lines: [{ text: 'The sun rises in the east. ' + long, translation: 'Mặt trời mọc ở đằng đông.' }] }),
    step(9, 'RECAP', { cards: ['He/She/It + V-s/es', long] }),
  ],
}
const roadmap = { levels: [{ id: 1, code: 'L1', title: 'Level 1', topics: [{ id: 10, title: 'Unit 1', skill: null, isFreeTrial: false, locked: false, completedLessons: 0, totalLessons: 1, xpEarned: 0, status: 'IN_PROGRESS',
  lessons: [{ id: 103, title: 'Thì hiện tại đơn', type: 'GRAMMAR', durationSec: null, order: 1, completed: false, watchedSec: 0, maxPositionSec: 0, lastWatchedAt: null, steps: true }], banks: [],
  flashcards: [{ id: 3, title: 'Từ vựng sân bay', cardCount: 2, completed: false }],
  sections: [{ id: 50, title: 'Phần 1', skill: null, items: [{ kind: 'LESSON', id: 103 }, { kind: 'FLASHCARD', id: 3 }] }] }] }], resume: null }
const course = { id: 7, slug: 'ielts', title: 'IELTS', status: 'DRAFT', sequential: true, ielts: false, deliveryMode: 'SELF_PACED' }
const set = { id: 3, topicId: 20, title: 'Từ vựng sân bay', status: 'DRAFT' }
const lesson = { id: 30, topicId: 20, type: 'GRAMMAR', title: 'Bài bước', durationSec: null, sortOrder: 0, status: 'DRAFT', videoSource: null, videoRef: null, presentation: 'STEPS', estimatedMinutes: 10, learningObjective: 'Hiểu thì', banks: [] }
const tree = { course, levels: [{ level: { id: 10, courseId: 7, code: 'A1', title: 'Sơ cấp', sortOrder: 0, status: 'DRAFT' }, topics: [{ topic: { id: 20, levelId: 10, title: 'Unit 1', sortOrder: 0, isFreeTrial: false, skill: null, status: 'DRAFT' },
  lessons: [lesson], banks: [], flashcardSets: [set], layout: { version: 1, sections: [{ id: 50, title: 'Từ vựng', skill: null, items: [{ kind: 'LESSON', id: 30 }, { kind: 'FLASHCARD', id: 3 }] }], unsectioned: [] } }] }] }
const ref = (id: number, title: string) => ({ id, slug: 'k' + id, title })
const stepOf = (id: number, type: string, content: object) => ({ id, type, content, complete: true })

async function mock(page: Page, opts: { permissions?: string[]; saveDelay?: number } = {}) {
  const problems: string[] = []
  const sent: { url: string; body: unknown }[] = []
  page.on('console', (m) => m.type() === 'error' && problems.push(m.text()))
  page.on('pageerror', (e) => problems.push(String(e)))
  await page.route('**/api/**', async (route) => {
    const req = route.request()
    const p = new URL(req.url()).pathname
    const m = req.method()
    if (m !== 'GET') sent.push({ url: m + ' ' + p, body: req.postDataJSON() })
    if (p === '/api/auth/refresh') return route.fulfill(ok({ accessToken: 't', expiresIn: 900, user: { id: 1, displayName: 'Lan', role: 'STUDENT' } }))
    if (p === '/api/me/permissions') return route.fulfill(ok({ permissions: opts.permissions ?? ['learn.access'] }))
    if (p === '/api/me') return route.fulfill(ok({ id: 1, email: 'lan@example.com', emailVerified: true, role: 'STUDENT', displayName: 'Lan', selfLevel: null }))
    if (p === '/api/me/courses') return route.fulfill(ok([{ courseId: 1, slug: 'ielts-1', title: 'IELTS', targetType: 'IELTS', status: 'ACTIVE', expiresAt: null, lastActivityAt: null, completedLessons: 0, totalLessons: 1, answeredQuestions: 0, correctQuestions: 0 }]))
    if (p === '/api/me/courses/1/roadmap') return route.fulfill(ok(roadmap))
    if (p === '/api/me/flashcard-sets/3') return route.fulfill(ok({ courseId: 1, set: { id: 3, topicId: 10, title: set.title }, cards, progress: { flippedCardIds: [], rememberedCardIds: [], completedAt: null } }))
    if (p.startsWith('/api/me/flashcard-sets/3/cards/')) return route.fulfill(ok({ flippedCardIds: [1, 2], rememberedCardIds: [], completedAt: p.endsWith('/2') ? '2026-12-25T00:00:00Z' : null }))
    if (p === '/api/lessons/103') return route.fulfill(ok({ id: 103, title: 'Thì hiện tại đơn', type: 'GRAMMAR', durationSec: null, presentation: 'STEPS', video: null, courseId: 1, courseSlug: 'ielts-1', courseTitle: 'IELTS', topicId: 10, topicTitle: 'Unit 1', levelId: 1 }))
    if (p === '/api/lessons/103/progress') return route.fulfill(ok({ lessonId: 103, watchedSec: 0, maxPositionSec: 0, completed: false, completedAt: null }))
    if (p === '/api/lessons/103/steps') return route.fulfill(ok(steps))
    if (p.endsWith('/check')) return route.fulfill(ok({ tries: 1, correct: false, answer: (req.postDataJSON() as { answer: unknown }).answer, hint: 'Nhìn vào chủ ngữ' }))
    if (p.endsWith('/pass')) return route.fulfill({ status: 204 })
    if (p.endsWith('/steps/complete')) return route.fulfill(ok({ completed: true }))
    if (p === '/api/products') return route.fulfill(ok([{ id: 6, included: [ref(1, 'IELTS Foundation · Mất gốc → 4.5 cho người mới bắt đầu')], choices: [ref(2, 'Viết học thuật nâng cao cho người đi làm'), ref(3, 'Nói'), ref(4, 'IELTS Intermediate · 5.0 → 7.0 · Nghe Nói Đọc Viết')], choiceMax: 1 }]))
    if (p === '/api/catalog/courses/ielts') return route.fulfill(ok({ slug: 'ielts', title: 'IELTS', products: [{ id: 6, name: 'Gói 12 tháng', priceVnd: 1790000, accessDays: 365 }] }))
    if (p === '/api/admin/cms/courses/7') return route.fulfill(ok(tree))
    if (p === '/api/admin/cms/flashcard-sets/3') return route.fulfill(ok({ set, cards }))
    if (p === '/api/admin/cms/lessons/30/steps') {
      if (m === 'PUT') {
        if (opts.saveDelay) await new Promise((r) => setTimeout(r, opts.saveDelay))
        const b = req.postDataJSON() as { steps: { id?: number; type: string; content: object }[] }
        return route.fulfill(ok({ version: 2, audioUrls: {}, steps: b.steps.map((s, i) => stepOf(s.id ?? 100 + i, s.type, s.content)) }))
      }
      return route.fulfill(ok({ version: 1, audioUrls: {}, steps: [stepOf(1, 'RECAP', { cards: ['Một'] }), stepOf(2, 'RULE', { ...(steps.steps[3].content as object) })] }))
    }
    return route.fulfill(ok({ error: { code: 'not_mocked', message: 'x' } }, 404))
  })
  return { problems, sent }
}

// Trang không cuộn ngang, và không phần tử nhìn thấy nào thò ra ngoài khung mà không có vùng cuộn riêng.
async function noOverflow(page: Page, where: string) {
  const out = await page.evaluate(() => {
    const width = document.documentElement.clientWidth
    const bad = [...document.querySelectorAll<HTMLElement>('body *')].filter((e) => {
      const r = e.getBoundingClientRect()
      if (!r.width || !r.height || (r.right <= width + 1 && r.left >= -1)) return false
      if (getComputedStyle(e).position === 'fixed' || e.closest('[aria-hidden=true],.sr-only')) return false
      for (let p = e.parentElement; p; p = p.parentElement) if (getComputedStyle(p).overflowX !== 'visible') return false
      return true
    })
    return { scroll: document.documentElement.scrollWidth - width, bad: bad.slice(0, 3).map((e) => e.outerHTML.slice(0, 160)) }
  })
  expect.soft(out, where).toEqual({ scroll: 0, bad: [] })
}
const shot = (page: Page, name: string) => (shots ? page.screenshot({ path: shots + '/' + name + '.png', fullPage: true }) : undefined)
const real = (problems: string[]) => problems.filter((x) => !x.includes('404'))

for (const vp of viewports) {
  test.describe(vp.name, () => {
    test.use({ viewport: { width: vp.width, height: vp.height } })

    test('học thẻ từ chỉ bằng bàn phím', async ({ page }) => {
      const { problems, sent } = await mock(page)
      await page.goto('/the-tu/3')
      const face = page.getByRole('button', { name: /Lật thẻ apple/ })
      await face.focus()
      await shot(page, 'the-tu-truoc-' + vp.name)
      await page.keyboard.press('Enter')
      await expect(page.getByText('quả táo')).toBeVisible()
      await page.keyboard.press('Tab')
      await page.keyboard.press('Tab')
      await expect(page.getByRole('button', { name: 'Nhớ rồi' })).toBeFocused()
      await page.keyboard.press('Enter')
      await expect(page.getByRole('button', { name: new RegExp('Lật thẻ ' + long) })).toBeFocused()
      await noOverflow(page, 'từ dài')
      await page.keyboard.press('Space')
      await shot(page, 'the-tu-sau-' + vp.name)
      await noOverflow(page, 'nghĩa dài')
      await page.getByRole('button', { name: 'Nhớ rồi' }).click()
      await expect(page.getByRole('region', { name: 'Học xong' })).toBeVisible()
      await shot(page, 'the-tu-xong-' + vp.name)
      expect(sent.map((s) => s.url)).toEqual(expect.arrayContaining(['PUT /api/me/flashcard-sets/3/cards/1', 'PUT /api/me/flashcard-sets/3/cards/2']))
      expect(real(problems)).toEqual([])
    })

    test('học đủ chín loại bước', async ({ page }) => {
      const { problems, sent } = await mock(page)
      await page.goto('/bai-giang/103')
      await page.getByRole('button', { name: 'Bắt đầu' }).click()
      for (let i = 1; i <= 9; i++) {
        await expect(page.getByText(i + '/9', { exact: true })).toBeVisible()
        await noOverflow(page, 'bước ' + i)
        await shot(page, 'buoc-' + i + '-' + vp.name)
        if (i === 1) {
          await page.getByRole('button', { name: 'Tên', exact: true }).focus()
          await page.keyboard.press('Space')
          await page.getByRole('button', { name: 'Kiểm tra' }).focus()
          await page.keyboard.press('Enter')
          await expect(page.getByText('Nhìn vào chủ ngữ')).toBeVisible()
          await shot(page, 'buoc-1-sai-' + vp.name)
          await noOverflow(page, 'bong bóng Cam')
          // cuộn hết trang mà nút của bước vẫn nằm dưới bong bóng hoặc thanh dưới thì học viên không bấm được
          await page.evaluate(() => window.scrollTo(0, document.body.scrollHeight))
          for (const name of ['Kiểm tra', 'Bỏ qua bước']) {
            const cover = await page.getByRole('button', { name }).evaluate((b) => {
              b.scrollIntoView({ block: 'center' })
              const r = b.getBoundingClientRect()
              const top = document.elementFromPoint(r.x + r.width / 2, r.y + r.height / 2)
              return !!top && (b.contains(top) || top === b) ? null : (top?.closest('[role=region],section,nav,div')?.getAttribute('aria-label') ?? top?.outerHTML.slice(0, 120) ?? 'ngoài màn hình')
            })
            expect.soft(cover, 'nút ' + name + ' bị che').toBeNull()
          }
          await shot(page, 'buoc-1-cuon-het-' + vp.name)
          await page.getByRole('button', { name: 'Đóng gợi ý' }).click()
        }
        await page.getByRole('button', { name: /^(Bỏ qua bước|Tiếp tục)$/ }).click()
      }
      await expect(page.getByRole('button', { name: 'Xem lại bài' })).toBeVisible()
      await noOverflow(page, 'kết quả')
      await shot(page, 'buoc-ket-qua-' + vp.name)
      // màn kết quả hiện trước khi gửi xong các bước
      await expect.poll(() => sent.filter((s) => s.url.endsWith('/steps/complete')).length).toBe(1)
      expect(real(problems)).toEqual([])
    })

    test('chọn khóa tặng', async ({ page }) => {
      const { problems } = await mock(page)
      await page.goto('/thanh-toan?khoa=ielts')
      const box = page.getByRole('checkbox', { name: 'Nói', exact: true })
      await box.focus()
      await page.keyboard.press('Space')
      await expect(box).toBeChecked()
      await expect(page.getByRole('checkbox', { name: /Viết học thuật/ })).toBeDisabled()
      await noOverflow(page, 'khóa tặng')
      await shot(page, 'khoa-tang-' + vp.name)
      expect(real(problems)).toEqual([])
    })

    test('soạn bước', async ({ page }) => {
      const { problems } = await mock(page, { permissions: ['cms.content'] })
      await page.goto('/quan-tri/cms/khoa-hoc/7/bai-giang/30')
      for (const [i, type] of ['SCENARIO', 'PATTERN_HUNT', 'GROUP_SORT', 'RULE', 'ERROR_CORRECTION', 'QUICK_PRACTICE', 'REAL_USE', 'BILINGUAL_READING'].entries()) {
        await page.getByLabel('Loại bước').selectOption(type)
        await page.getByRole('button', { name: 'Thêm bước' }).click()
        await noOverflow(page, 'soạn ' + type)
        if (i % 3 === 0) await shot(page, 'soan-buoc-' + type + '-' + vp.name)
      }
      await page.getByRole('button', { name: 'Xem trước' }).click()
      await noOverflow(page, 'xem trước')
      expect(real(problems)).toEqual([])
    })

    test('soạn thẻ', async ({ page }) => {
      const { problems } = await mock(page, { permissions: ['cms.content'] })
      await page.goto('/quan-tri/cms/khoa-hoc/7')
      await page.getByRole('button', { name: set.title }).first().click()
      const dialog = page.getByRole('dialog', { name: 'Bộ thẻ từ' })
      await dialog.getByLabel('Từ · Thẻ mới').fill('bye')
      await noOverflow(page, 'soạn thẻ')
      const inner = await dialog.evaluate((d) => [d, ...d.querySelectorAll('*')].filter((e) => e.scrollWidth > e.clientWidth + 1 && ['auto', 'scroll'].includes(getComputedStyle(e).overflowX)).length)
      expect.soft(inner, 'popup cuộn ngang').toBe(0)
      await shot(page, 'soan-the-' + vp.name)
      await dialog.getByRole('button', { name: 'Xem trước' }).click()
      await noOverflow(page, 'xem trước thẻ')
      await page.keyboard.press('Escape')
      await expect(dialog).toBeHidden()
      expect(real(problems)).toEqual([])
    })
  })
}

test('gõ tiếp trong lúc đang lưu các bước thì chữ không mất', async ({ page }) => {
  const { sent } = await mock(page, { permissions: ['cms.content'], saveDelay: 1500 })
  await page.goto('/quan-tri/cms/khoa-hoc/7/bai-giang/30')
  await page.getByRole('button', { name: /1\. Ghi nhớ/ }).click()
  const title = page.getByLabel('Tiêu đề bước')
  await title.fill('Bản một')
  await page.getByRole('button', { name: 'Lưu các bước' }).click()
  await expect.poll(() => sent.filter((s) => s.url.startsWith('PUT')).length).toBe(1)
  if (await title.isDisabled()) return // khóa ô trong lúc lưu cũng đạt
  await title.fill('Bản một và phần gõ thêm')
  await page.waitForTimeout(2000)
  await expect(title).toHaveValue('Bản một và phần gõ thêm')
  await expect(page.getByRole('button', { name: 'Lưu các bước' })).toBeEnabled()
})
