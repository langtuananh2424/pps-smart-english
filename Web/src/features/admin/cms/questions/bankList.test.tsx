import { QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { setAccessToken } from '../../../../lib/api'
import { makeQueryClient } from '../../../../lib/queryClient'
import { json, mockApi } from '../../../../testUtils'
import { bankRoutes } from './routes'

// FR-ADM-02: danh sách bộ câu hỏi tìm trên toàn CMS, khóa học và topic chỉ là bộ lọc.
const C = '/api/admin/cms'
const url = (q = '', page = 1) => `${C}/banks?${q}limit=20&page=${page}`
const S = url()
const updated = new Date(2026, 11, 14, 13, 5).toISOString()
const item = (id: number, over: object = {}) => ({
  id, title: `Bộ ${id}`, mode: 'PRACTICE', purpose: 'COURSE', isTrial: false, status: 'DRAFT', questionCount: 3,
  courseId: 1, courseTitle: 'IELTS', topicId: 2, topicTitle: 'Unit 1', updatedAt: updated, ...over,
})
const tree = {
  course: { id: 1, title: 'IELTS' },
  levels: [{ level: { id: 1, title: 'Level 1' }, topics: [
    { topic: { id: 2, title: 'Unit 1', skill: 'READING' }, lessons: [] },
    { topic: { id: 3, title: 'Unit 2', skill: null }, lessons: [] },
  ] }],
}
const counts = [{ courseId: 1, topicId: 2, total: 2, draft: 1 }]
const base = {
  [`${C}/courses?limit=100`]: () => json(200, { data: [{ id: 1, title: 'IELTS' }], nextCursor: null }),
  [`${C}/courses/1`]: () => json(200, tree),
  [`${C}/banks/counts`]: () => json(200, counts),
}

function renderAt(path: string) {
  const router = createMemoryRouter(bankRoutes.map((r) => ({ ...r, path: `/${r.path}` })), { initialEntries: [path] })
  render(
    <QueryClientProvider client={makeQueryClient()}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
}

beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

describe('Ngân hàng câu hỏi hai cột (D-213)', () => {
  test('chưa chọn chủ đề: "Mới tạo gần đây" kèm đường dẫn khóa › chủ đề, chế độ, số câu, trạng thái, sửa lần cuối', async () => {
    mockApi({
      ...base,
      [S]: () => json(200, { data: [item(5, { isTrial: true, status: 'PUBLISHED', mode: 'EXAM' }), item(4)], nextCursor: null }),
    })
    renderAt('/ngan-hang')
    expect(await screen.findByRole('heading', { name: 'Mới tạo gần đây' })).toBeInTheDocument()
    const list = within(await screen.findByRole('list', { name: 'Bộ câu hỏi' }))
    expect(await list.findByRole('link', { name: 'Bộ 5' })).toHaveAttribute('href', '/quan-tri/cms/ngan-hang/5')
    expect(list.getAllByText('IELTS › Unit 1')).toHaveLength(2)
    expect(list.getByText('· Thi')).toBeInTheDocument()
    expect(list.getByText('· Học thử')).toBeInTheDocument()
    expect(list.getByText('Xuất bản')).toBeInTheDocument()
    expect(list.getAllByText('· Sửa 14/12/2026 13:05')).toHaveLength(2)
  })

  test('cây liệt kê khóa kèm tổng số bộ; mở ra thấy chủ đề với số bộ, kỹ năng và dấu chưa có bộ', async () => {
    mockApi({ ...base, [S]: () => json(200, { data: [], nextCursor: null }) })
    renderAt('/ngan-hang')
    const course = await screen.findByRole('button', { name: /^IELTS\s*2$/ })
    await userEvent.click(course)
    const unit1 = await screen.findByRole('button', { name: /^Unit 1/ })
    expect(unit1).toHaveTextContent('Đọc')
    expect(unit1).toHaveTextContent('2')
    expect(screen.queryByRole('button', { name: /^Level 1/ })).toBeNull()
    expect(within(screen.getByRole('button', { name: /^Unit 2/ })).getByRole('img', { name: 'Chưa có bộ câu hỏi' })).toBeInTheDocument()
    expect(within(unit1).queryByRole('img', { name: 'Chưa có bộ câu hỏi' })).toBeNull()
  })

  test('chọn chủ đề: lọc bộ theo topic, hiện tiêu đề khóa › chủ đề và nút Tạo bộ, không lặp đường dẫn', async () => {
    const calls = mockApi({
      ...base,
      [S]: () => json(200, { data: [item(1)], nextCursor: null }),
      [url('courseId=1&topicId=2&')]: () => json(200, { data: [item(7)], nextCursor: null }),
    })
    renderAt('/ngan-hang')
    await userEvent.click(await screen.findByRole('button', { name: /^IELTS/ }))
    await userEvent.click(await screen.findByRole('button', { name: /^Unit 1/ }))
    const list = within(await screen.findByRole('list', { name: 'Bộ câu hỏi' }))
    expect(await list.findByRole('link', { name: 'Bộ 7' })).toBeInTheDocument()
    expect(list.queryByText('IELTS › Unit 1')).toBeNull()
    expect(screen.getByRole('heading', { name: 'IELTS › Unit 1' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Tạo bộ' })).toBeInTheDocument()
    expect(calls).toContain(url('courseId=1&topicId=2&'))
  })

  test('gõ tên (trễ 300ms) tìm trên mọi khóa, bỏ lọc chủ đề, kèm đường dẫn', async () => {
    const calls = mockApi({
      ...base,
      [S]: () => json(200, { data: [item(1)], nextCursor: null }),
      [url('courseId=1&topicId=2&')]: () => json(200, { data: [item(7)], nextCursor: null }),
      [url('q=abc&')]: () => json(200, { data: [item(2, { courseTitle: 'TOEIC', topicTitle: 'Part 5' })], nextCursor: null }),
    })
    renderAt('/ngan-hang?course=1&topic=2')
    await screen.findByText('Bộ 7')
    await userEvent.type(screen.getByLabelText('Tìm bộ câu hỏi'), 'abc')
    expect(await screen.findByText('Bộ 2')).toBeInTheDocument()
    expect(screen.getByText('TOEIC › Part 5')).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Kết quả tìm kiếm' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Tạo bộ' })).toBeNull()
    expect(calls.filter((u) => u.includes('q='))).toEqual([url('q=abc&')])
  })

  test('lọc nhanh Luyện tập / Học thử / Nháp gửi lên máy chủ để tổng số đúng', async () => {
    mockApi({
      ...base,
      [S]: () => json(200, { data: [item(1, { status: 'PUBLISHED' }), item(2, { mode: 'EXAM', status: 'PUBLISHED' }), item(3, { isTrial: true, status: 'PUBLISHED' })], nextCursor: null }),
      [url('mode=PRACTICE&')]: () => json(200, { data: [item(1), item(3)], nextCursor: null, total: 2 }),
      [url('trial=true&')]: () => json(200, { data: [item(3)], nextCursor: null, total: 1 }),
      [url('status=DRAFT&')]: () => json(200, { data: [], nextCursor: null, total: 0 }),
    })
    renderAt('/ngan-hang')
    await screen.findByText('Bộ 1')
    await userEvent.click(screen.getByRole('button', { name: 'Luyện tập' }))
    expect(await screen.findByText('Tổng 2 dòng')).toBeInTheDocument()
    expect(screen.queryByText('Bộ 2')).toBeNull()
    expect(screen.getByText('Bộ 1')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Học thử' }))
    expect(await screen.findByText('Tổng 1 dòng')).toBeInTheDocument()
    expect(screen.getByText('Bộ 3')).toBeInTheDocument()
    expect(screen.queryByText('Bộ 1')).toBeNull()
    await userEvent.click(screen.getByRole('button', { name: 'Nháp' }))
    expect(await screen.findByText('Không có bộ câu hỏi nào khớp')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Tất cả' }))
    expect(await screen.findByText('Bộ 2')).toBeInTheDocument()
  })

  test('ô tìm của cây lọc khóa theo tên chủ đề', async () => {
    mockApi({ ...base, [`${C}/courses?limit=100`]: () => json(200, { data: [{ id: 1, title: 'IELTS' }, { id: 9, title: 'TOEIC' }], nextCursor: null }),
      [`${C}/courses/9`]: () => json(200, { course: { id: 9, title: 'TOEIC' }, levels: [] }), [S]: () => json(200, { data: [], nextCursor: null }) })
    renderAt('/ngan-hang')
    await screen.findByRole('button', { name: /^TOEIC/ })
    await userEvent.type(screen.getByLabelText('Tìm khóa học hoặc chủ đề'), 'unit 2')
    expect(await screen.findByRole('button', { name: /^Unit 2/ })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /^TOEIC/ })).toBeNull()
  })

  describe('hai mục khóa và bỏ cấp độ khi khóa chỉ có một (D-215)', () => {
    const two = {
      course: { id: 3, title: 'Giao tiếp' },
      levels: [
        { level: { id: 10, title: 'Sơ cấp' }, topics: [{ topic: { id: 30, title: 'Chào hỏi' }, lessons: [] }] },
        { level: { id: 11, title: 'Trung cấp' }, topics: [{ topic: { id: 31, title: 'Đặt phòng' }, lessons: [] }] },
      ],
    }
    const mixed = (courses: object[]) => mockApi({
      ...base,
      [`${C}/courses?limit=100`]: () => json(200, { data: courses, nextCursor: null }),
      [`${C}/courses/3`]: () => json(200, two),
      [S]: () => json(200, { data: [], nextCursor: null }),
    })
    const courses = [
      { id: 1, title: 'IELTS', deliveryMode: 'SELF_PACED' },
      { id: 3, title: 'Giao tiếp', deliveryMode: 'CLASS_BASED' },
      { id: 4, title: 'TOEIC', deliveryMode: 'SELF_PACED' },
    ]

    test('Khóa có lớp ở trên, Khóa tự học ở dưới, giữ thứ tự API trong mỗi mục', async () => {
      mixed(courses)
      renderAt('/ngan-hang')
      await screen.findByRole('button', { name: /^IELTS/ })
      const names = (label: string) => within(screen.getByRole('list', { name: label })).getAllByRole('button', { name: /\d$/ }).map((b) => b.textContent?.replace(/\d+$/, ''))
      expect(names('Khóa có lớp')).toEqual(['Giao tiếp'])
      expect(names('Khóa tự học')).toEqual(['IELTS', 'TOEIC'])
      const heads = screen.getAllByRole('heading', { level: 3 }).map((h) => h.textContent)
      expect(heads).toEqual(['Khóa có lớp', 'Khóa tự học'])
    })

    test('chỉ có một loại khóa thì chỉ một tiêu đề', async () => {
      mixed([courses[0], courses[2]])
      renderAt('/ngan-hang')
      await screen.findByRole('button', { name: /^IELTS/ })
      expect(screen.getAllByRole('heading', { level: 3 }).map((h) => h.textContent)).toEqual(['Khóa tự học'])
    })

    test('khóa 1 cấp độ không có dòng cấp độ mà vẫn chọn được chủ đề', async () => {
      const calls = mixed(courses)
      renderAt('/ngan-hang')
      await userEvent.click(await screen.findByRole('button', { name: /^IELTS/ }))
      await userEvent.click(await screen.findByRole('button', { name: /^Unit 1/ }))
      expect(screen.queryByRole('button', { name: /^Level 1/ })).toBeNull()
      await waitFor(() => expect(calls).toContain(url('courseId=1&topicId=2&')))
    })

    test('khóa 2 cấp độ còn dòng cấp độ', async () => {
      mixed(courses)
      renderAt('/ngan-hang')
      await userEvent.click(await screen.findByRole('button', { name: /^Giao tiếp/ }))
      expect(await screen.findByRole('button', { name: /^Sơ cấp/ })).toBeInTheDocument()
      expect(screen.getByRole('button', { name: /^Trung cấp/ })).toBeInTheDocument()
    })

    test('lọc theo tên cấp độ của khóa 1 cấp độ vẫn ra chủ đề dù dòng cấp độ bị ẩn', async () => {
      mixed(courses)
      renderAt('/ngan-hang')
      await screen.findByRole('button', { name: /^IELTS/ })
      await userEvent.type(screen.getByLabelText('Tìm khóa học hoặc chủ đề'), 'level 1')
      expect(await screen.findByRole('button', { name: /^Unit 1/ })).toBeInTheDocument()
      expect(screen.queryByRole('button', { name: /^Level 1/ })).toBeNull()
    })
  })

  test('bấm số trang thay danh sách bằng trang kế', async () => {
    mockApi({ ...base, [S]: () => json(200, { data: [item(1)], nextCursor: null, total: 21 }), [url('', 2)]: () => json(200, { data: [item(9)], nextCursor: null, total: 21 }) })
    renderAt('/ngan-hang')
    await screen.findByText('Bộ 1')
    await userEvent.click(screen.getByRole('button', { name: 'Trang 2' }))
    expect(await screen.findByText('Bộ 9')).toBeInTheDocument()
    expect(screen.queryByText('Bộ 1')).toBeNull()
    expect(screen.getByText('Hiện 21–21 trong 21')).toBeInTheDocument()
  })

  test('không có kết quả: Không có bộ câu hỏi nào khớp', async () => {
    mockApi({ ...base, [S]: () => json(200, { data: [], nextCursor: null }) })
    renderAt('/ngan-hang')
    expect(await screen.findByText('Không có bộ câu hỏi nào khớp')).toBeInTheDocument()
  })

  test('Thuộc tính của kết quả mở form với bộ đầy đủ lấy từ máy chủ', async () => {
    const full = { ...item(5), topicId: 2, lessonId: null, timeLimitSec: null, playbackMode: 'FREE', playLimit: null, passPct: 70 }
    mockApi({ ...base, [S]: () => json(200, { data: [item(5)], nextCursor: null }), [`${C}/banks/5`]: () => json(200, { bank: full, questions: [], groups: [], topicLessons: [] }) })
    renderAt('/ngan-hang')
    await screen.findByText('Bộ 5')
    await userEvent.click(screen.getByRole('button', { name: 'Thao tác bộ Bộ 5' }))
    await userEvent.click(screen.getByRole('menuitem', { name: 'Thuộc tính' }))
    expect(await screen.findByLabelText('Tên bộ câu hỏi')).toHaveValue('Bộ 5')
  })
})
