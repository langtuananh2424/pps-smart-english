import { fireEvent, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../lib/api'
import { auth, json, mockApi, renderAt } from '../../testUtils'

const base = { '/api/auth/refresh': () => json(200, auth), '/api/me': () => json(200, { displayName: 'Lan' }) }
const START = '/api/me/flashcard-sets/5/practice'
const ANSWERS = '/api/me/vocab-practices/9/answers'
const opts = (...texts: string[]) => texts.map((text, i) => ({ id: i + 1, text }))
const word = (w: string, meaning = `nghĩa ${w}`, example: string | null = null) => ({ word: w, meaning, example })

const meaning = { id: 1, kind: 'MEANING_CHOICE', retry: false, word: 'apple', options: opts('sông', 'quả táo', 'ghế', 'cửa') }
const match = { id: 2, kind: 'MATCH', retry: false, items: opts('river', 'chair'), options: opts('ghế', 'sông') }
const spell = { id: 3, kind: 'SPELL', retry: false, meaning: 'mèo', options: opts('t', 'c', 'a') }
const gap = { id: 4, kind: 'GAP', retry: false, meaning: 'cửa sổ', sentence: 'Open the _____.', firstLetter: 'w', length: 6 }
const listen = { id: 5, kind: 'LISTEN_CHOICE', retry: false, audioUrl: 'https://cdn.test/a.mp3', options: opts('ship', 'sheep', 'shop', 'chip') }
const image = { id: 6, kind: 'IMAGE_CHOICE', retry: false, word: 'dog', options: opts('chó', 'mèo', 'gà', 'vịt').map((o) => ({ ...o, imageUrl: `https://cdn.test/${o.id}.png` })) }

const session = (questions: unknown[], extra = {}) => () => json(200, { id: 9, setId: 5, courseId: 1, title: 'Trái cây', questions, ...extra })
const summary = (extra = {}) => ({ correctWords: 1, totalWords: 1, wrongWords: [], first: false, ...extra })
const click = (name: string | RegExp) => userEvent.click(screen.getByRole('button', { name }))

beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

test('trả lời sai thấy đáp án, từ đó quay lại cuối phiên, xong thì có kết quả và XP', async () => {
  const sent: unknown[] = []
  mockApi({
    ...base,
    [START]: session([meaning]),
    [ANSWERS]: (body) => {
      sent.push(body)
      return sent.length === 1
        ? json(200, { result: { correct: false, skipped: false, option: 2, words: [word('apple', 'quả táo', 'An apple.')] }, retries: [{ ...meaning, id: 2, retry: true }] })
        : json(200, { result: { correct: true, skipped: false, option: 2, words: [word('apple', 'quả táo')] }, retries: [], summary: sent.length > 2 ? summary() : summary({ correctWords: 0, wrongWords: [word('apple', 'quả táo')], first: true }) })
    },
    '/api/me/xp/flashcard-sets/5': () => json(200, { xp: 10 }),
  })
  renderAt('/the-tu/5/luyen')
  await userEvent.click(await screen.findByRole('radio', { name: /sông/ }))
  expect(await screen.findByText('Chưa đúng')).toBeInTheDocument()
  expect(screen.getByText('An apple.')).toBeInTheDocument()
  expect(screen.getByRole('progressbar')).toHaveAttribute('aria-valuemax', '2')
  const next = screen.getByRole('button', { name: 'Tiếp' })
  expect(next).toHaveFocus()
  await userEvent.keyboard('{Enter}')

  expect(screen.getByRole('heading', { name: /Chọn nghĩa đúng/ })).toHaveFocus()
  expect(screen.getByText('Làm lại')).toBeInTheDocument()
  await userEvent.click(screen.getByRole('radio', { name: /quả táo/ }))
  await userEvent.click(await screen.findByRole('button', { name: 'Xem kết quả' }))
  expect(screen.getByRole('heading', { name: 'Đúng 0/1 từ' })).toBeInTheDocument()
  expect(await screen.findByText('+10 XP')).toBeInTheDocument()
  expect(sent).toEqual([{ questionId: 1, answer: { option: 1 } }, { questionId: 2, answer: { option: 2 } }])

  // phiên sau không được cộng XP nữa thì không báo lại
  await click('Luyện tiếp')
  await userEvent.click(await screen.findByRole('radio', { name: /quả táo/ }))
  await userEvent.click(await screen.findByRole('button', { name: 'Xem kết quả' }))
  expect(screen.getByRole('heading', { name: 'Đúng 1/1 từ' })).toBeInTheDocument()
  expect(screen.queryByText('+10 XP')).toBeNull()
})

test('Nối cặp, Xếp chữ, Điền từ gửi đúng định dạng máy chủ', async () => {
  const sent: { answer: unknown }[] = []
  const words = [[word('river', 'sông'), word('chair', 'ghế')], [word('cat', 'mèo')], [word('window', 'cửa sổ')]]
  mockApi({
    ...base,
    [START]: session([match, spell, gap]),
    [ANSWERS]: (body) => {
      const i = sent.push(body as { answer: unknown }) - 1
      const answer = (body as { answer: object }).answer
      return json(200, { result: { correct: i > 0, skipped: false, answer, matches: i === 0 ? { 1: 2, 2: 1 } : undefined, words: words[i] }, retries: [], ...(i === 2 && { summary: summary() }) })
    },
  })
  renderAt('/the-tu/5/luyen')
  await screen.findByRole('heading', { name: 'Nối từ với nghĩa' })
  expect(screen.getByRole('button', { name: 'Kiểm tra' })).toBeDisabled()
  const left = within(screen.getByRole('group', { name: 'Các vế bên trái' }))
  const right = within(screen.getByRole('group', { name: 'Các vế bên phải' }))
  for (const [a, b] of [['river', 'ghế'], ['chair', 'sông']]) {
    await userEvent.click(left.getByRole('button', { name: a }))
    await userEvent.click(right.getByRole('button', { name: b }))
  }
  await click('Kiểm tra')
  expect(within(await screen.findByText('Chưa đúng').then((e) => e.parentElement!)).getAllByRole('listitem')).toHaveLength(2)
  await click('Tiếp')

  for (const c of ['c', 'a', 't']) await click(`Chữ ${c}`)
  await click('Kiểm tra')
  await userEvent.click(await screen.findByRole('button', { name: 'Tiếp' }))

  await userEvent.type(screen.getByLabelText(/Bắt đầu bằng “w” · 6 ký tự/), 'window{Enter}')
  await userEvent.click(await screen.findByRole('button', { name: 'Xem kết quả' }))
  expect(screen.getByRole('heading', { name: 'Đúng 1/1 từ' })).toBeInTheDocument()
  expect(sent.map((s) => s.answer)).toEqual([{ matches: { 1: 1, 2: 2 } }, { order: [2, 3, 1] }, { text: 'window' }])
})

test('vào lại thì tới câu chưa làm; mất mạng không mất câu trả lời', async () => {
  let fail = true
  const sent: unknown[] = []
  mockApi({
    ...base,
    [START]: session([{ ...meaning, result: { correct: true, skipped: false, words: [] } }, gap]),
    [ANSWERS]: (body) => {
      sent.push(body)
      return fail ? json(503) : json(200, { result: { correct: true, skipped: false, words: [word('window')] }, retries: [], summary: summary() })
    },
  })
  renderAt('/the-tu/5/luyen')
  const input = await screen.findByLabelText(/Bắt đầu bằng/)
  expect(screen.getByRole('progressbar')).toHaveAttribute('aria-valuenow', '1')
  await userEvent.type(input, 'window')
  await click('Kiểm tra')
  expect(await screen.findByRole('alert')).toHaveTextContent('Chưa gửi được')
  expect(input).toHaveValue('window')
  fail = false
  await click('Thử lại')
  expect(await screen.findByText('Đúng rồi!')).toBeInTheDocument()
  expect(sent[1]).toEqual(sent[0])
})

test('audio hỏng thì tải lại hoặc bỏ qua; bị chặn tự phát thì không coi là hỏng', async () => {
  let error = new DOMException('x', 'NotAllowedError')
  vi.stubGlobal('Audio', class { play = () => Promise.reject(error) })
  const sent: unknown[] = []
  const calls = mockApi({
    ...base,
    [START]: session([listen]),
    [ANSWERS]: (body) => {
      sent.push(body)
      return json(200, { result: { skipped: true, option: 1, words: [word('ship')] }, retries: [], summary: summary({ correctWords: 0, totalWords: 0 }) })
    },
  })
  renderAt('/the-tu/5/luyen')
  await userEvent.click(await screen.findByRole('button', { name: 'Nghe' }))
  expect(screen.queryByRole('alert')).toBeNull()
  error = new DOMException('x', 'NotSupportedError')
  await click('Nghe')
  expect(await screen.findByRole('alert')).toHaveTextContent('Không tải được âm thanh')
  await click('Tải lại')
  await waitFor(() => expect(calls.filter((c) => c.endsWith('/practice'))).toHaveLength(2))
  await waitFor(() => expect(screen.queryByRole('alert')).toBeNull())
  await click('Nghe')
  await userEvent.click(await screen.findByRole('button', { name: 'Bỏ qua' }))
  expect(await screen.findByText('Đã bỏ qua')).toBeInTheDocument()
  expect(sent).toEqual([{ questionId: 5, skipped: true }])
  await click('Xem kết quả')
  expect(screen.getByRole('heading', { name: 'Đã xong' })).toBeInTheDocument()
})

test('ảnh có mô tả là nghĩa, ảnh hỏng thì bỏ qua được', async () => {
  mockApi({ ...base, [START]: session([image]) })
  renderAt('/the-tu/5/luyen')
  fireEvent.error(await screen.findByRole('img', { name: 'mèo' }))
  expect(screen.getByRole('alert')).toHaveTextContent('Không tải được ảnh')
  expect(screen.getByRole('button', { name: 'Bỏ qua' })).toBeInTheDocument()
})

test('phiên hết hạn thì bắt đầu lại, bộ tạm đóng thì báo', async () => {
  let starts = 0
  mockApi({
    ...base,
    [START]: () => (++starts === 1 ? session([meaning])() : json(409, { error: { code: 'vocab_practice_closed', message: 'Bài luyện đang tạm đóng' } })),
    [ANSWERS]: () => json(409, { error: { code: 'vocab_session_expired', message: 'Bài luyện đã hết hạn' } }),
  })
  renderAt('/the-tu/5/luyen')
  await userEvent.click(await screen.findByRole('radio', { name: /sông/ }))
  await userEvent.click(await screen.findByRole('button', { name: 'Bắt đầu lại' }))
  expect(await screen.findByText('Bài luyện đang tạm đóng')).toBeInTheDocument()
  expect(screen.getByRole('link', { name: 'Về bộ thẻ' })).toHaveAttribute('href', '/the-tu/5')
})

test('màn thẻ từ hiện nút Luyện từ ngay khi lật hết thẻ', async () => {
  let done = false
  const card = { id: 1, word: 'apple', partOfSpeech: null, pronunciation: null, audioAssetId: null, meaning: 'táo', example: null, imageAssetId: null, audioUrl: null, imageUrl: null }
  mockApi({
    ...base,
    '/api/me/flashcard-sets/5': () => json(200, { courseId: 1, set: { id: 5, topicId: 10, title: 'Trái cây' }, cards: [card], progress: { flippedCardIds: [], rememberedCardIds: [], completedAt: null }, practice: { available: done, openSession: false } }),
    '/api/me/flashcard-sets/5/cards/1': () => {
      done = true
      return json(200, { flippedCardIds: [1], rememberedCardIds: [], completedAt: '2026-12-31T00:00:00Z' })
    },
  })
  renderAt('/the-tu/5?khoa=1&unit=10')
  await userEvent.click(await screen.findByRole('button', { name: 'Lật thẻ apple' }))
  expect(await screen.findByRole('link', { name: 'Luyện từ' })).toHaveAttribute('href', '/the-tu/5/luyen?khoa=1&unit=10')
})
