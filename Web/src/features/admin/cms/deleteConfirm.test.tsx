import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../../lib/api'
import { auth, json, mockApi, renderAt } from '../../../testUtils'

const course = {
  id: 7, slug: 'ielts', title: 'IELTS cơ bản', description: null, targetType: null, status: 'DRAFT',
  sequential: true, lessonCompletePercent: 80, examUnlockPercent: 70, examRetakes: 2, deliveryMode: 'SELF_PACED',
}
const lesson = { id: 30, topicId: 20, type: 'VOCABULARY', title: 'Bài 1', durationSec: 120, sortOrder: 0, status: 'DRAFT', videoSource: 'YOUTUBE', videoRef: 'abc', banks: [] }
const tree = {
  course,
  levels: [{
    level: { id: 10, courseId: 7, code: 'A1', title: 'Sơ cấp', sortOrder: 0, status: 'DRAFT' },
    topics: [{ topic: { id: 20, levelId: 10, title: 'Chào hỏi', sortOrder: 0, isFreeTrial: false, skill: 'LISTENING', status: 'DRAFT' }, lessons: [lesson] }],
  }],
}
const base = { '/api/auth/refresh': () => json(200, auth), '/api/me/permissions': () => json(200, { permissions: ['cms.content'] }), '/api/admin/cms/courses/7': () => json(200, tree) }
const pick = async (row: string, item: string) => {
  await userEvent.click(screen.getByRole('button', { name: `Thao tác ${row}` }))
  await userEvent.click(screen.getByRole('menuitem', { name: item }))
}

beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

describe('xác nhận xóa cả nhánh', () => {
  test('hiện số mục sẽ xóa, không tính chính mục đang xóa', async () => {
    mockApi({ ...base, '/api/admin/cms/topics/20/delete-preview': () => json(200, { counts: { levels: 0, topics: 1, lessons: 2, banks: 1, questions: 12 }, blockers: [] }) })
    renderAt('/quan-tri/cms/khoa-hoc/7')
    await screen.findByText('Chào hỏi')
    await pick('Chào hỏi', 'Xóa')
    expect(await screen.findByText('Xóa luôn 2 bài giảng, 1 bộ câu hỏi, 12 câu hỏi.')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Xác nhận xóa' })).toBeEnabled()
  })

  test('có blockers thì khóa nút Xóa và gợi ý ngừng xuất bản', async () => {
    const calls = mockApi({
      ...base,
      '/api/admin/cms/levels/10/delete-preview': () => json(200, { counts: { levels: 1, topics: 1, lessons: 1, banks: 0, questions: 0 }, blockers: ['3 học viên đăng ký', '12 lượt làm bài'] }),
    })
    renderAt('/quan-tri/cms/khoa-hoc/7')
    await screen.findByText('Chào hỏi')
    await pick('Sơ cấp', 'Xóa')
    expect(await screen.findByRole('alert')).toHaveTextContent('Không xóa được: đã có 3 học viên đăng ký, 12 lượt làm bài. Hãy ngừng xuất bản thay vì xóa.')
    const confirm = screen.getByRole('button', { name: 'Xác nhận xóa' })
    expect(confirm).toBeDisabled()
    await userEvent.click(confirm)
    await waitFor(() => expect(calls.some((c) => c.includes('DELETE'))).toBe(false))
  })
})
