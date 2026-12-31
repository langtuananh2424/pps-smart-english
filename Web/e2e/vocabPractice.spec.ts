import { expect, test, type Page } from '@playwright/test'

// FR-LMS-08: đi hết 6 dạng câu bằng bàn phím và chuột, không tràn ngang ở 360px.
const ok = (body: unknown) => ({ status: 200, contentType: 'application/json', body: JSON.stringify(body) })
const svg = (color: string) => `data:image/svg+xml,${encodeURIComponent(`<svg xmlns="http://www.w3.org/2000/svg" width="400" height="300"><rect width="400" height="300" fill="${color}"/></svg>`)}`
const opts = (...texts: string[]) => texts.map((text, i) => ({ id: i + 1, text }))
const words = (...list: [string, string, string?][]) => list.map(([word, meaning, example]) => ({ word, meaning, example: example ?? null }))

const questions = [
  { id: 1, kind: 'MATCH', retry: false, items: opts('responsibility', 'environment', 'river', 'look after'), options: opts('dòng sông', 'chăm sóc, trông nom', 'trách nhiệm phải làm', 'môi trường') },
  { id: 2, kind: 'MEANING_CHOICE', retry: false, word: 'apple', options: opts('quả lê', 'quả táo', 'cái ghế', 'cửa sổ') },
  { id: 3, kind: 'IMAGE_CHOICE', retry: false, word: 'dog', options: opts('con chó', 'con mèo', 'con gà', 'con vịt').map((o, i) => ({ ...o, imageUrl: svg(['tan', 'gray', 'gold', 'teal'][i]) })) },
  { id: 4, kind: 'LISTEN_CHOICE', retry: false, audioUrl: 'https://cdn.test/a.mp3', options: opts('ship', 'sheep', 'shop', 'chip') },
  { id: 5, kind: 'SPELL', retry: false, meaning: 'có trách nhiệm', options: opts(...'nsiblerespo'.split('')) },
  { id: 6, kind: 'GAP', retry: false, meaning: 'cửa sổ', sentence: 'Please open the _____ because it is hot in here.', firstLetter: 'w', length: 6 },
]
const results: Record<number, object> = {
  1: { correct: false, matches: { 1: 3, 2: 4, 3: 1, 4: 2 }, words: words(['responsibility', 'trách nhiệm phải làm', 'Safety is our responsibility.'], ['environment', 'môi trường'], ['river', 'dòng sông'], ['look after', 'chăm sóc, trông nom']) },
  2: { correct: false, option: 2, words: words(['apple', 'quả táo', 'An apple a day keeps the doctor away.']) },
  3: { correct: true, option: 1, words: words(['dog', 'con chó']) },
  4: { correct: true, option: 2, words: words(['sheep', 'con cừu']) },
  5: { correct: true, text: 'responsible', words: words(['responsible', 'có trách nhiệm']) },
  6: { correct: true, text: 'window', words: words(['window', 'cửa sổ']) },
}

async function mock(page: Page) {
  await page.route('**/api/**', (route) => {
    const url = new URL(route.request().url()).pathname
    if (url === '/api/auth/refresh') return route.fulfill(ok({ accessToken: 't', user: { id: 1, email: 'a@b.c', displayName: 'Lan' } }))
    if (url === '/api/me/flashcard-sets/5/practice') return route.fulfill(ok({ id: 9, setId: 5, courseId: 1, title: 'Bộ 1', questions }))
    if (url === '/api/me/xp/flashcard-sets/5') return route.fulfill(ok({ xp: 10 }))
    if (url === '/api/me/vocab-practices/9/answers') {
      const { questionId, answer } = route.request().postDataJSON()
      const last = questionId === 6
      return route.fulfill(ok({ result: { skipped: false, answer, ...results[questionId] }, retries: [], ...(last && { summary: { correctWords: 6, totalWords: 9, wrongWords: words(['apple', 'quả táo'], ['river', 'dòng sông']), first: true } }) }))
    }
    return route.fulfill({ status: 404, contentType: 'application/json', body: '{}' })
  })
}

for (const [name, width, height] of [['điện thoại', 360, 740], ['máy tính', 1280, 800]] as const) {
  test(`luyện hết phiên trên ${name}`, async ({ page }) => {
    await page.setViewportSize({ width, height })
    await mock(page)
    const noOverflow = async (step: string) => {
      expect(await page.evaluate(() => document.documentElement.scrollWidth - window.innerWidth), step).toBeLessThanOrEqual(0)
      if (process.env.SHOTS) await page.screenshot({ path: `${process.env.SHOTS}/${width}-${step}.png`, fullPage: true })
    }
    await page.goto('/the-tu/5/luyen')
    const left = page.getByRole('group', { name: 'Các vế bên trái' })
    const right = page.getByRole('group', { name: 'Các vế bên phải' })
    for (const [a, b] of [['responsibility', 'dòng sông'], ['environment', 'môi trường'], ['river', 'trách nhiệm phải làm'], ['look after', 'chăm sóc, trông nom']]) {
      await left.getByRole('button', { name: a }).click()
      await right.getByRole('button', { name: b }).click()
    }
    await page.getByRole('button', { name: 'Kiểm tra' }).press('Enter')
    await expect(page.getByRole('status').filter({ hasText: 'Chưa đúng' }).getByRole('listitem')).toHaveCount(2)
    await noOverflow('1-match')
    const next = page.getByRole('button', { name: 'Tiếp' })
    await expect(next).toBeFocused()
    await page.keyboard.press('Enter')

    await page.keyboard.press('Tab')
    await page.keyboard.press('Enter') // lựa chọn đầu tiên, sai
    await expect(page.getByText('Chưa đúng')).toBeVisible()
    const answer = page.getByRole('radio', { name: /quả táo/ })
    await answer.hover({ force: true })
    await expect(answer).toHaveClass(/bg-success-bg/)
    await expect(answer).not.toHaveClass(/hover:/)
    await noOverflow('2-meaning')
    await next.click()

    await noOverflow('3-image')
    await page.getByRole('radio', { name: 'con chó' }).click()
    await next.click()
    await noOverflow('4-listen')
    await page.getByRole('radio', { name: /sheep/ }).click()
    await next.click()

    for (const letter of 'responsible') await page.getByRole('button', { name: `Chữ ${letter}`, exact: true, pressed: false }).first().click()
    await noOverflow('5-spell')
    await page.getByRole('button', { name: 'Kiểm tra' }).click()
    await next.click()

    await page.getByLabel(/Bắt đầu bằng/).fill('window')
    await noOverflow('6-gap')
    await page.keyboard.press('Enter')
    await page.getByRole('button', { name: 'Xem kết quả' }).click()
    await expect(page.getByText('+10 XP')).toBeVisible()
    await noOverflow('7-result')
  })
}
