import { act, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../../lib/api'
import { auth, json, mockApi, renderAt } from '../../../testUtils'

// Tester (FR-LMS-06, D-226): tình huống lỗi mạng và gửi trùng ở popup Sắp xếp nội dung.
const L = { kind: 'LESSON', id: 1 }
const tree = {
  course: { id: 7, slug: 'k', title: 'Khóa', description: null, targetType: null, status: 'DRAFT', sequential: true, lessonCompletePercent: 80, examUnlockPercent: 70, examRetakes: 2, deliveryMode: 'SELF_PACED' },
  levels: [{
    level: { id: 10, courseId: 7, code: 'A1', title: 'Sơ cấp', sortOrder: 0, status: 'PUBLISHED' },
    topics: [{
      topic: { id: 20, levelId: 10, title: 'Chào hỏi', sortOrder: 0, isFreeTrial: false, skill: null, status: 'PUBLISHED' },
      lessons: [{ id: 1, topicId: 20, type: 'VOCABULARY', title: 'Bài một', durationSec: 60, sortOrder: 0, status: 'PUBLISHED', videoSource: null, videoRef: null, banks: [] }],
      banks: [], layout: { version: 4, sections: [{ id: 50, title: 'Từ vựng', skill: null, items: [L] }], unsectioned: [] },
    }],
  }],
}
const title = () => within(screen.getByRole('dialog')).getAllByLabelText('Tên phần')[0] as HTMLInputElement

async function open() {
  renderAt('/quan-tri/cms/khoa-hoc/7')
  await userEvent.click(await screen.findByRole('button', { name: 'Thao tác Chào hỏi' }))
  await userEvent.click(screen.getByRole('menuitem', { name: 'Sắp xếp nội dung' }))
  await screen.findByRole('dialog', { name: 'Sắp xếp nội dung' })
}

beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

const api = (tree_: () => Response, put: () => Response = () => json(404)) =>
  mockApi({
    '/api/auth/refresh': () => json(200, auth),
    '/api/me/permissions': () => json(200, { permissions: ['cms.content', 'cms.manage'] }),
    '/api/admin/cms/courses/7': tree_,
    '/api/admin/cms/topics/20/layout': put,
  })
const denied = () => json(404, { error: { code: 'x', message: 'Lỗi đọc cây' } })

test('Tải lại sau 409 mà đọc cây lỗi: báo lỗi, giữ bản nháp, không dựng lại popup từ cây cũ', async () => {
  let down = false
  api(() => (down ? denied() : json(200, tree)), () => json(409, { error: { code: 'layout_changed', message: 'Bố cục đã được người khác sửa. Hãy tải lại.' } }))
  await open()
  await userEvent.type(title(), ' mới')
  await userEvent.click(screen.getByRole('button', { name: 'Lưu' }))
  await screen.findByRole('button', { name: 'Tải lại' })
  down = true
  await userEvent.click(screen.getByRole('button', { name: 'Tải lại' }))
  expect(await screen.findByText('Lỗi đọc cây')).toBeInTheDocument()
  expect(title().value).toBe('Từ vựng mới')
})

test('đang soạn mà lần đọc nền của cây bị lỗi (quay lại tab): bản nháp chưa lưu vẫn còn', async () => {
  let down = false
  const calls = api(() => (down ? denied() : json(200, tree)))
  await open()
  await userEvent.type(title(), ' mới')
  down = true
  const before = calls.filter((c) => c.endsWith('/courses/7')).length
  act(() => void window.dispatchEvent(new Event('visibilitychange')))
  await waitFor(() => expect(calls.filter((c) => c.endsWith('/courses/7')).length).toBeGreaterThan(before))
  await act(() => new Promise((r) => setTimeout(r, 50)))
  expect(title().value).toBe('Từ vựng mới')
})

test('tên phần dạng HTML hiện nguyên chữ, không thành thẻ', async () => {
  const html = '<img src=x onerror=alert(1)>'
  const evil = structuredClone(tree)
  evil.levels[0].topics[0].layout.sections[0].title = html
  mockApi({
    '/api/auth/refresh': () => json(200, auth),
    '/api/me/permissions': () => json(200, { permissions: ['cms.content', 'cms.manage'] }),
    '/api/admin/cms/courses/7': () => json(200, evil),
  })
  renderAt('/quan-tri/cms/khoa-hoc/7')
  expect(await screen.findByText(html)).toBeInTheDocument()
  expect(document.querySelector('img[src="x"]')).toBeNull()
})
