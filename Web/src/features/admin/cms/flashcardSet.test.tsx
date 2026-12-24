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
