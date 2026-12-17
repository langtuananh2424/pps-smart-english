import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../../lib/api'
import { auth, json, mockApi, renderAt } from '../../../testUtils'

const base = { '/api/auth/refresh': () => json(200, auth), '/api/me/permissions': () => json(200, { permissions: ['cms.content'] }) }
const course = { id: 7, slug: 'ielts', title: 'IELTS cơ bản', description: null, targetType: null, status: 'DRAFT', sequential: true, lessonCompletePercent: 80, examUnlockPercent: 70, examRetakes: 2, deliveryMode: 'SELF_PACED' }
const lesson = (id: number, title: string, status = 'PUBLISHED') => ({ id, topicId: 20, type: 'VOCABULARY', title, durationSec: 60, sortOrder: id, status, videoSource: null, videoRef: null, banks: [] })
const topicView = { id: 20, levelId: 10, title: 'Chào hỏi', sortOrder: 0, isFreeTrial: false, skill: null, status: 'PUBLISHED' }
const L = (id: number) => ({ kind: 'LESSON', id })
const B = (id: number) => ({ kind: 'BANK', id })
const bank = { id: 7, title: 'Bộ ôn tập', status: 'PUBLISHED', mode: 'PRACTICE' }
const treeOf = (layout?: unknown) => ({
  course,
  levels: [{
    level: { id: 10, courseId: 7, code: 'A1', title: 'Sơ cấp', sortOrder: 0, status: 'PUBLISHED' },
    topics: [{ topic: topicView, lessons: [lesson(1, 'Bài một'), lesson(2, 'Bài hai', 'DRAFT')], banks: [bank], layout }],
  }],
})
const sectioned = {
  version: 4,
  sections: [{ id: 50, title: 'Từ vựng', skill: 'VOCABULARY', items: [L(1), B(7)] }, { id: 51, title: 'Nháp thôi', skill: null, items: [L(2)] }],
  unsectioned: [],
}
const err = (status: number, code: string, message: string) => json(status, { error: { code, message } })

const openDialog = async () => {
  await userEvent.click(await screen.findByRole('button', { name: 'Thao tác Chào hỏi' }))
  await userEvent.click(screen.getByRole('menuitem', { name: 'Sắp xếp nội dung' }))
  return within(await screen.findByRole('dialog', { name: 'Sắp xếp nội dung' }))
}

beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

describe('cây khóa: chủ đề có phần học', () => {
  test('hiện tiêu đề phần kèm kỹ năng và số mục, bộ bài tập là một dòng riêng', async () => {
    mockApi({ ...base, '/api/admin/cms/courses/7': () => json(200, treeOf(sectioned)) })
    renderAt('/quan-tri/cms/khoa-hoc/7')
    expect((await screen.findByText('2 mục')).parentElement).toHaveTextContent('Từ vựngTừ vựng2 mục') // tên phần, nhãn kỹ năng, số mục
    expect(screen.getByText('Bộ ôn tập')).toBeInTheDocument()
    expect(screen.getByText('Nháp thôi')).toBeInTheDocument()
  })

  test('đang lọc: danh sách bài khớp, không có tiêu đề phần', async () => {
    mockApi({ ...base, '/api/admin/cms/courses/7': () => json(200, treeOf(sectioned)) })
    renderAt('/quan-tri/cms/khoa-hoc/7')
    await screen.findByText('Bộ ôn tập')
    await userEvent.type(screen.getByRole('searchbox', { name: 'Tìm bài giảng' }), 'một')
    expect(screen.queryByText('Bộ ôn tập')).toBeNull()
    expect(screen.queryByText('Nháp thôi')).toBeNull()
    expect(screen.getByText('Bài một')).toBeInTheDocument()
  })
})

describe('popup Sắp xếp nội dung', () => {
  test('chưa có phần: mẫu Theo sách tạo 4 phần, mục nằm ở Chưa xếp; chuyển mục rồi Lưu gửi PUT đúng version', async () => {
    const puts: unknown[] = []
    mockApi({
      ...base,
      '/api/admin/cms/courses/7': () => json(200, treeOf({ version: 2, sections: [], unsectioned: [L(1), L(2), B(7)] })),
      '/api/admin/cms/topics/20/layout': (body, init) => {
        puts.push([init?.method, body])
        return json(200, { version: 3, sections: [], unsectioned: [] })
      },
    })
    renderAt('/quan-tri/cms/khoa-hoc/7')
    const d = await openDialog()
    expect(d.getByRole('button', { name: 'Lưu' })).toBeDisabled()
    await userEvent.click(d.getByRole('button', { name: 'Theo sách' }))
    expect(d.getAllByLabelText('Tên phần').map((i) => (i as HTMLInputElement).value)).toEqual(['Lesson 1', 'Lesson 2', 'Lesson 3', 'Lesson 4'])
    expect(within(d.getByRole('region', { name: 'Chưa xếp' })).getAllByRole('listitem')).toHaveLength(3)
    await userEvent.selectOptions(d.getByLabelText('Phần của Bài một'), 'Lesson 1')
    await userEvent.selectOptions(d.getByLabelText('Phần của Bộ ôn tập'), 'Lesson 1')
    await userEvent.click(d.getByRole('button', { name: 'Đưa Bộ ôn tập lên' }))
    await userEvent.click(d.getByRole('button', { name: 'Lưu' }))
    await waitFor(() => expect(puts).toHaveLength(1))
    expect(puts[0]).toEqual([
      'PUT',
      {
        version: 2,
        sections: [
          { id: null, title: 'Lesson 1', skill: null, items: [B(7), L(1)] },
          { id: null, title: 'Lesson 2', skill: null, items: [] },
          { id: null, title: 'Lesson 3', skill: null, items: [] },
          { id: null, title: 'Lesson 4', skill: null, items: [] },
        ],
        unsectioned: [L(2)],
      },
    ])
    await waitFor(() => expect(screen.queryByRole('dialog', { name: 'Sắp xếp nội dung' })).toBeNull())
  })

  test('phần còn mục: nút xóa bị khóa kèm chú thích; chuyển hết mục thì xóa được', async () => {
    mockApi({ ...base, '/api/admin/cms/courses/7': () => json(200, treeOf(sectioned)) })
    renderAt('/quan-tri/cms/khoa-hoc/7')
    const d = await openDialog()
    expect(d.getByRole('button', { name: 'Xóa phần Từ vựng' })).toBeDisabled()
    expect(d.getAllByText('Chuyển hết mục trước khi xóa').length).toBeGreaterThan(0)
    await userEvent.selectOptions(d.getByLabelText('Phần của Bài hai'), 'Từ vựng')
    expect(d.getByRole('button', { name: 'Xóa phần Nháp thôi' })).toBeEnabled()
    await userEvent.click(d.getByRole('button', { name: 'Xóa phần Nháp thôi' }))
    expect(d.queryByLabelText(/Kỹ năng của Nháp thôi/)).toBeNull()
  })

  test('phần không có mục xuất bản ghi Học viên chưa thấy; tên trống khóa nút Lưu', async () => {
    mockApi({ ...base, '/api/admin/cms/courses/7': () => json(200, treeOf(sectioned)) })
    renderAt('/quan-tri/cms/khoa-hoc/7')
    const d = await openDialog()
    expect(within(d.getByRole('region', { name: 'Phần Nháp thôi' })).getByText('Học viên chưa thấy')).toBeInTheDocument()
    expect(within(d.getByRole('region', { name: 'Phần Từ vựng' })).queryByText('Học viên chưa thấy')).toBeNull()
    await userEvent.clear(d.getAllByLabelText('Tên phần')[1])
    expect(d.getByRole('button', { name: 'Lưu' })).toBeDisabled()
    expect(d.getByText('Nhập tên phần.')).toBeInTheDocument()
  })

  test('409 layout_changed: hiện thông báo của máy chủ và Tải lại đọc lại cây, bỏ bản nháp', async () => {
    let layout: unknown = sectioned
    mockApi({
      ...base,
      '/api/admin/cms/courses/7': () => json(200, treeOf(layout)),
      '/api/admin/cms/topics/20/layout': () => err(409, 'layout_changed', 'Bố cục đã được người khác sửa. Hãy tải lại.'),
    })
    renderAt('/quan-tri/cms/khoa-hoc/7')
    const d = await openDialog()
    await userEvent.type(d.getAllByLabelText('Tên phần')[0], ' mới')
    await userEvent.click(d.getByRole('button', { name: 'Lưu' }))
    expect(await d.findByText('Bố cục đã được người khác sửa. Hãy tải lại.')).toBeInTheDocument()
    layout = { version: 5, sections: [{ id: 50, title: 'Bản của người khác', skill: null, items: [L(1), B(7), L(2)] }], unsectioned: [] }
    await userEvent.click(d.getByRole('button', { name: 'Tải lại' }))
    // Tải lại dựng lại popup từ cây mới nên lấy lại hộp thoại.
    await waitFor(() => expect((within(screen.getByRole('dialog')).getAllByLabelText('Tên phần')[0] as HTMLInputElement).value).toBe('Bản của người khác'))
    expect(screen.queryByRole('button', { name: 'Tải lại' })).toBeNull()
  })

  test('lỗi khác (400) dùng thông báo ghi thường, không có Tải lại', async () => {
    mockApi({
      ...base,
      '/api/admin/cms/courses/7': () => json(200, treeOf(sectioned)),
      '/api/admin/cms/topics/20/layout': () => err(400, 'validation_failed', 'Tên phần không hợp lệ'),
    })
    renderAt('/quan-tri/cms/khoa-hoc/7')
    const d = await openDialog()
    await userEvent.type(d.getAllByLabelText('Tên phần')[0], 'x')
    await userEvent.click(d.getByRole('button', { name: 'Lưu' }))
    expect(await d.findByText('Tên phần không hợp lệ')).toBeInTheDocument()
    expect(d.queryByRole('button', { name: 'Tải lại' })).toBeNull()
  })
})
