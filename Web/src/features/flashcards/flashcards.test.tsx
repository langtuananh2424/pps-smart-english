import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../lib/api'
import { auth, json, mockApi, renderAt } from '../../testUtils'

const base = { '/api/auth/refresh': () => json(200, auth), '/api/me': () => json(200, { displayName: 'Lan' }) }
const card = (id: number, word: string, extra = {}) => ({
  id, word, partOfSpeech: 'n', pronunciation: null, audioAssetId: null, meaning: `nghĩa ${word}`, example: null, imageAssetId: null, audioUrl: null, imageUrl: null, ...extra,
})
const study = (progress = {}, cards = [card(1, 'apple'), card(2, 'pear', { audioUrl: 'https://cdn.test/a.mp3' })]) => ({
  courseId: 1,
  set: { id: 5, topicId: 10, title: 'Trái cây' },
  cards,
  progress: { flippedCardIds: [], rememberedCardIds: [], completedAt: null, ...progress },
})
const saved = (completedAt: string | null = null) => () => json(200, { flippedCardIds: [], rememberedCardIds: [], completedAt })

beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

test('lật bằng bàn phím, thẻ chưa nhớ quay lại cuối lượt, xong thì học lại được', async () => {
  const puts: unknown[] = []
  const put = (body: unknown) => {
    puts.push(body)
    return saved('2026-12-24T00:00:00Z')()
  }
  mockApi({ ...base, '/api/me/flashcard-sets/5': () => json(200, study()), '/api/me/flashcard-sets/5/cards/1': put, '/api/me/flashcard-sets/5/cards/2': put })
  renderAt('/the-tu/5')

  const first = await screen.findByRole('button', { name: 'Lật thẻ apple' })
  expect(screen.queryByRole('button', { name: 'Nghe' })).toBeNull() // không có audio thì ẩn
  expect(screen.queryByRole('button', { name: 'Nhớ rồi' })).toBeNull()
  first.focus()
  await userEvent.keyboard('{Enter}')
  expect(screen.getByText('nghĩa apple')).toBeInTheDocument()
  await userEvent.click(screen.getByRole('button', { name: 'Chưa nhớ' }))

  const second = screen.getByRole('button', { name: 'Lật thẻ pear' })
  expect(second).toHaveFocus()
  expect(screen.getByRole('button', { name: 'Nghe' })).toBeInTheDocument()
  await userEvent.click(second)
  await userEvent.click(screen.getByRole('button', { name: 'Nhớ rồi' }))

  await userEvent.click(screen.getByRole('button', { name: 'Lật thẻ apple' }))
  await userEvent.click(screen.getByRole('button', { name: 'Nhớ rồi' }))
  expect(screen.getByRole('heading', { name: 'Bạn đã nhớ hết thẻ' })).toBeInTheDocument()
  expect(puts[0]).toEqual({ flipped: true })
  expect(puts[1]).toEqual({ flipped: true, remembered: false })
  await userEvent.click(screen.getByRole('button', { name: 'Học lại' }))
  expect(screen.getByRole('progressbar')).toHaveAttribute('aria-valuenow', '0')
})

test('vào lại chỉ còn thẻ chưa nhớ; lưu lỗi thì báo và gửi lại được', async () => {
  let fail = true
  const calls = mockApi({
    ...base,
    '/api/me/flashcard-sets/5': () => json(200, study({ flippedCardIds: [1], rememberedCardIds: [1] })),
    '/api/me/flashcard-sets/5/cards/2': () => (fail ? json(500) : saved()()),
  })
  renderAt('/the-tu/5')
  const pear = await screen.findByRole('button', { name: 'Lật thẻ pear' })
  expect(screen.getByRole('progressbar')).toHaveAttribute('aria-valuenow', '1')
  await userEvent.click(pear)
  expect(await screen.findByRole('alert')).toHaveTextContent('Chưa lưu được')
  fail = false
  await userEvent.click(screen.getByRole('button', { name: 'Thử lại' }))
  await waitFor(() => expect(screen.queryByRole('alert')).toBeNull())
  expect(calls.filter((c) => c.endsWith('/cards/2'))).toHaveLength(2)
})

test('unit còn khóa thì sang màn điều kiện mở', async () => {
  mockApi({
    ...base,
    '/api/me/flashcard-sets/5': () => json(403, { error: { code: 'unit_locked', message: 'khóa', details: { courseId: 1, topicId: 10 } } }),
  })
  const router = renderAt('/the-tu/5')
  await waitFor(() => expect(router.state.location.pathname).toBe('/bai-giang/khoa/1/unit/10'))
})
