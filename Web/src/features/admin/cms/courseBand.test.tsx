import { QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { ApiError, setAccessToken } from '../../../lib/api'
import { makeQueryClient } from '../../../lib/queryClient'
import { auth, json, mockApi, renderAt } from '../../../testUtils'
import { WriteError } from '../ui'
import { NodeRow } from './NodeRow'

const base = { '/api/auth/refresh': () => json(200, auth), '/api/me/permissions': () => json(200, { permissions: ['cms.content', 'cms.manage'] }) }
const err = (message: string, details?: unknown) => json(400, { error: { code: 'validation', message, details } })

const course = {
  id: 7, slug: 'ielts', title: 'IELTS cơ bản', description: null, targetType: null, status: 'DRAFT',
  sequential: true, ielts: false, lessonCompletePercent: 80, examUnlockPercent: 70, examRetakes: 2, deliveryMode: 'SELF_PACED',
}
const lesson = { id: 30, topicId: 20, type: 'THEORY', title: 'Bài 1', durationSec: null, sortOrder: 0, status: 'DRAFT', banks: [] }
const treeOf = (c: object) => ({
  course: c,
  levels: [{ level: { id: 10, courseId: 7, code: 'A1', title: 'Sơ cấp', sortOrder: 0, status: 'DRAFT' }, topics: [{ topic: { id: 20, levelId: 10, title: 'Chào hỏi', sortOrder: 0, isFreeTrial: false, skill: null, status: 'DRAFT' }, lessons: [lesson] }] }],
})

beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

// Mock PATCH trả course; còn lại trả cây.
const settingsApi = (c: object, bodies: unknown[]) =>
  mockApi({ ...base, '/api/admin/cms/courses/7': (b, init) => (init?.method === 'PATCH' ? (bodies.push(b), json(200, c)) : json(200, treeOf(c))) })

describe('Cấu hình khóa: dải band (FR-GOAL-03)', () => {
  test('nhập đủ cặp thì gửi bandFrom và bandTo', async () => {
    const bodies: unknown[] = []
    settingsApi(course, bodies)
    renderAt('/quan-tri/cms/khoa-hoc/7/cau-hinh')
    await userEvent.type(await screen.findByLabelText('Band đầu vào'), '5')
    await userEvent.type(screen.getByLabelText('Band đầu ra'), '6.5')
    await userEvent.click(screen.getByRole('button', { name: 'Lưu cấu hình' }))
    expect(await screen.findByText('Đã lưu cấu hình.')).toBeInTheDocument()
    expect(bodies).toEqual([{ bandFrom: 5, bandTo: 6.5 }])
  })

  test('chặn đầu vào >= đầu ra, thiếu một đầu và bước lẻ; không gửi', async () => {
    const bodies: unknown[] = []
    settingsApi(course, bodies)
    renderAt('/quan-tri/cms/khoa-hoc/7/cau-hinh')
    const from = await screen.findByLabelText('Band đầu vào')
    const to = screen.getByLabelText('Band đầu ra')
    const save = () => userEvent.click(screen.getByRole('button', { name: 'Lưu cấu hình' }))

    await userEvent.type(from, '6')
    await userEvent.type(to, '6')
    await save()
    expect(await screen.findByText('Band đầu ra phải lớn hơn band đầu vào')).toBeInTheDocument()

    await userEvent.clear(to)
    await save()
    expect(await screen.findByText('Nhập đủ cả band đầu vào và đầu ra')).toBeInTheDocument()

    await userEvent.type(to, '7.3')
    await save()
    expect(await screen.findByText('Band đầu ra từ 0 đến 9, bước 0.5')).toBeInTheDocument()
    expect(bodies).toHaveLength(0)
  })

  test('xóa trắng cả hai khi trước đó có thì gửi clearBand', async () => {
    const bodies: unknown[] = []
    settingsApi({ ...course, bandFrom: 5, bandTo: 6.5 }, bodies)
    renderAt('/quan-tri/cms/khoa-hoc/7/cau-hinh')
    const from = await screen.findByLabelText('Band đầu vào')
    expect(from).toHaveValue('5')
    await userEvent.clear(from)
    await userEvent.clear(screen.getByLabelText('Band đầu ra'))
    await userEvent.click(screen.getByRole('button', { name: 'Lưu cấu hình' }))
    expect(await screen.findByText('Đã lưu cấu hình.')).toBeInTheDocument()
    expect(bodies).toEqual([{ clearBand: true }])
  })
})

describe('Thêm bài giảng và lỗi xuất bản (FR-ADM-01)', () => {
  test('form thêm bài gửi durationSec', async () => {
    const posts: unknown[] = []
    mockApi({
      ...base,
      '/api/admin/cms/courses/7': () => json(200, treeOf(course)),
      '/api/admin/cms/topics/20/lessons': (b) => (posts.push(b), json(201, {})),
    })
    renderAt('/quan-tri/cms/khoa-hoc/7')
    await screen.findByText('Bài 1')
    await userEvent.click(screen.getByRole('button', { name: 'Thêm bài giảng' }))
    await userEvent.type(screen.getByLabelText('Tên bài giảng'), 'Bài mới')
    await userEvent.type(screen.getByLabelText('Thời lượng (giây)'), '90')
    await userEvent.click(screen.getAllByRole('button', { name: 'Thêm bài giảng' }).at(-1)!)
    await waitFor(() => expect(posts).toEqual([{ title: 'Bài mới', type: 'THEORY', durationSec: 90 }]))
  })

  test('WriteError hiện lý do chi tiết, không hiện tên trường, không lặp thông điệp chính', () => {
    const e = new ApiError(400, 'validation', 'Dữ liệu không hợp lệ', { durationSec: 'Cần có thời lượng lớn hơn 0 trước khi xuất bản', title: 'Dữ liệu không hợp lệ' })
    render(<WriteError error={e} />)
    const alert = screen.getByRole('alert')
    expect(alert).toHaveTextContent('Cần có thời lượng lớn hơn 0 trước khi xuất bản')
    expect(alert).not.toHaveTextContent('durationSec')
    expect(screen.getAllByText('Dữ liệu không hợp lệ')).toHaveLength(1)
  })

  test('lỗi xuất bản cũ trên dòng bài biến mất khi trạng thái bài đổi', async () => {
    mockApi({ ...base, '/api/admin/cms/lessons/30/publish': () => err('Dữ liệu không hợp lệ', { durationSec: 'Cần có thời lượng' }) })
    const ui = (status: 'DRAFT' | 'PUBLISHED') => (
      <QueryClientProvider client={makeQueryClient()}>
        <NodeRow kind="lessons" id={30} depth="lesson" title="Bài 1" status={status} />
      </QueryClientProvider>
    )
    const { rerender } = render(ui('DRAFT'))
    await userEvent.click(await screen.findByRole('button', { name: 'Thao tác Bài 1' }))
    await userEvent.click(screen.getByRole('menuitem', { name: 'Xuất bản' }))
    expect(await screen.findByText('Cần có thời lượng')).toBeInTheDocument()
    rerender(ui('PUBLISHED'))
    await waitFor(() => expect(screen.queryByRole('alert')).toBeNull())
  })
})
