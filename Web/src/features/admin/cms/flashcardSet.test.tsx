import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../../lib/api'
import { auth, json, mockApi, renderAt } from '../../../testUtils'

const base = { '/api/auth/refresh': () => json(200, auth), '/api/me/permissions': () => json(200, { permissions: ['cms.content'] }) }
const course = { id: 7, slug: 'ielts', title: 'IELTS cơ bản', description: null, targetType: null, status: 'DRAFT', sequential: true, lessonCompletePercent: 80, examUnlockPercent: 70, examRetakes: 2, deliveryMode: 'SELF_PACED' }
const set = { id: 3, topicId: 20, title: 'Chào hỏi', status: 'DRAFT' }
const tree = {
  course,
  levels: [{
    level: { id: 10, courseId: 7, code: 'A1', title: 'Sơ cấp', sortOrder: 0, status: 'PUBLISHED' },
    topics: [{
      topic: { id: 20, levelId: 10, title: 'Unit 1', sortOrder: 0, isFreeTrial: false, skill: null, status: 'PUBLISHED' },
      lessons: [], banks: [], flashcardSets: [set],
      layout: { version: 1, sections: [{ id: 50, title: 'Từ vựng', skill: null, items: [{ kind: 'FLASHCARD', id: 3 }] }], unsectioned: [] },
    }],
  }],
}
const card = { id: 1, word: 'hello', partOfSpeech: null, pronunciation: null, audioAssetId: null, meaning: 'xin chào', example: null, imageAssetId: null, audioUrl: null, imageUrl: null }

beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

test('mở bộ thẻ từ cây khóa, thêm thẻ, xem trước, lỗi xuất bản hiện ra', async () => {
  const posts: unknown[] = []
  mockApi({
    ...base,
    '/api/admin/cms/courses/7': () => json(200, tree),
    '/api/admin/cms/flashcard-sets/3': () => json(200, { set, cards: [card] }),
    '/api/admin/cms/flashcard-sets/3/cards': (body) => {
      posts.push(body)
      return json(200, { set, cards: [card] })
    },
    '/api/admin/cms/flashcard-sets/3/publish': () => json(400, { error: { code: 'flashcard_meaning_required', message: 'Thiếu nghĩa: bye' } }),
  })
  renderAt('/quan-tri/cms/khoa-hoc/7')
  await userEvent.click(await screen.findByRole('button', { name: 'Chào hỏi' }))
  const d = within(await screen.findByRole('dialog', { name: 'Bộ thẻ từ' }))

  const row = within(await d.findByRole('form', { name: 'Thẻ mới' }))
  await userEvent.type(row.getByLabelText('Từ · Thẻ mới'), 'bye')
  await userEvent.type(row.getByLabelText('Audio (mã media) · Thẻ mới'), 'M12{Enter}')
  await waitFor(() => expect(posts).toHaveLength(1))
  expect(posts[0]).toMatchObject({ word: 'bye', meaning: '', audioAssetId: 12, imageAssetId: null })

  await userEvent.click(d.getByRole('button', { name: 'Xem trước' }))
  await userEvent.click(d.getByRole('button', { name: 'Lật thẻ hello' }))
  expect(within(d.getByRole('region', { name: 'Xem trước' })).getByText('xin chào')).toBeInTheDocument()

  await userEvent.click(d.getByRole('button', { name: 'Xuất bản' }))
  expect(await d.findByText(/Thiếu nghĩa: bye/)).toBeInTheDocument()
})

test('bật luyện từ, thấy thẻ thiếu dữ liệu, xem thử câu kèm đáp án', async () => {
  let enabled = false
  let enough = true
  const puts: unknown[] = []
  const view = () => ({
    set: { ...set, practiceEnabled: enabled },
    cards: [card],
    practice: { enough, minCards: 4, images: 2, audios: 1, examples: 3, badExampleCardIds: [1] },
  })
  const opts = (...texts: string[]) => texts.map((text, i) => ({ id: i + 1, text }))
  const result = (extra: object) => ({ correct: true, skipped: false, words: [{ word: 'ship', meaning: 'tàu', example: null }], ...extra })
  const calls = mockApi({
    ...base,
    '/api/admin/cms/courses/7': () => json(200, tree),
    '/api/admin/cms/flashcard-sets/3': () => json(200, view()),
    '/api/admin/cms/flashcard-sets/3/practice': (body) => {
      puts.push(body)
      enabled = (body as { enabled: boolean }).enabled
      enough = false
      return json(200, view())
    },
    '/api/admin/cms/flashcard-sets/3/practice-preview': () => json(200, [
      { id: 1, kind: 'MATCH', retry: false, items: opts('cat', 'dog'), options: opts('chó', 'mèo'), result: result({ matches: { 1: 2, 2: 1 } }) },
      { id: 2, kind: 'LISTEN_CHOICE', retry: false, options: opts('sheep', 'ship'), result: result({ option: 2 }) },
      { id: 3, kind: 'GAP', retry: false, meaning: 'cửa sổ', sentence: 'Open the _____.', result: result({ text: 'window' }) },
    ]),
  })
  renderAt('/quan-tri/cms/khoa-hoc/7')
  await userEvent.click(await screen.findByRole('button', { name: 'Chào hỏi' }))
  const d = within(await screen.findByRole('dialog', { name: 'Bộ thẻ từ' }))
  const box = within(await d.findByRole('region', { name: 'Luyện từ' }))
  expect(box.getByText('1 thẻ · 2 ảnh · 1 audio · 3 ví dụ dùng được')).toBeInTheDocument()
  expect(within(d.getByRole('form', { name: 'Thẻ 1' })).getByText(/Ví dụ không chứa đúng từ/)).toBeInTheDocument()

  await userEvent.click(box.getByRole('button', { name: 'Xem thử' }))
  const list = await box.findByRole('list', { name: 'Câu luyện thử' })
  expect(list).toHaveTextContent('cat → mèo')
  expect(list).toHaveTextContent('Nghe: ship')
  expect(list).toHaveTextContent('ship ✓')
  expect(list).toHaveTextContent('cửa sổ: Open the _____. → window')
  await userEvent.click(box.getByRole('button', { name: 'Đổi câu khác' }))
  await waitFor(() => expect(calls.filter((c) => c.endsWith('practice-preview'))).toHaveLength(2))

  await userEvent.click(box.getByRole('switch', { name: 'Luyện từ' }))
  expect(await box.findByRole('alert')).toHaveTextContent('Cần ít nhất 4 thẻ khác nghĩa. Học viên tạm thời không thấy nút luyện.')
  expect(box.getByRole('switch', { name: 'Luyện từ' })).toBeChecked()
  expect(box.getByRole('switch', { name: 'Luyện từ' })).toBeEnabled()
  expect(puts).toEqual([{ enabled: true }])
})
