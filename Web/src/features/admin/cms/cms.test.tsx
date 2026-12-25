import { act, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../../lib/api'
import { auth, json, mockApi, renderAt } from '../../../testUtils'

const base = (list: string[]) => ({ '/api/auth/refresh': () => json(200, auth), '/api/me/permissions': () => json(200, { permissions: list }) })
const err = (status: number, code: string, message: string, details?: unknown) => json(status, { error: { code, message, details } })

const course = {
  id: 7, slug: 'ielts', title: 'IELTS cơ bản', description: null, targetType: null, status: 'DRAFT',
  sequential: true, lessonCompletePercent: 80, examUnlockPercent: 70, examRetakes: 2, deliveryMode: 'SELF_PACED',
}
const lesson = { id: 30, topicId: 20, type: 'VOCABULARY', title: 'Bài 1', durationSec: 120, sortOrder: 0, status: 'DRAFT', videoSource: 'YOUTUBE', videoRef: 'abc', banks: [{ id: 55, title: 'Bài tập Bài 1', status: 'DRAFT', mode: 'PRACTICE' }] }
const tree = {
  course,
  levels: [{
    level: { id: 10, courseId: 7, code: 'A1', title: 'Sơ cấp', sortOrder: 0, status: 'DRAFT' },
    topics: [{ topic: { id: 20, levelId: 10, title: 'Chào hỏi', sortOrder: 0, isFreeTrial: false, skill: 'LISTENING', status: 'DRAFT' }, lessons: [lesson, { ...lesson, id: 31, title: 'Bài 2', type: 'SKILLS', status: 'PUBLISHED', banks: [] }] }],
  }],
}

// Thao tác của dòng nằm trong menu ⋯.
const pick = async (rowTitle: string, item: string | RegExp) => {
  await userEvent.click(screen.getByRole('button', { name: `Thao tác ${rowTitle}` }))
  await userEvent.click(screen.getByRole('menuitem', { name: item }))
}

beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

describe('CMS khóa học', () => {
  test('không có quyền cms.content thì bị chặn, không gọi API', async () => {
    const calls = mockApi(base(['report.view']))
    renderAt('/quan-tri/cms/khoa-hoc')
    expect(await screen.findByRole('heading', { name: 'Không có quyền truy cập' })).toBeInTheDocument()
    expect(calls.some((c) => c.includes('/admin/cms'))).toBe(false)
  })

  test('danh sách khóa học hiện trạng thái và link tạo mới', async () => {
    mockApi({ ...base(['cms.content', 'cms.manage']), '/api/admin/cms/courses?limit=20&page=1': () => json(200, { data: [course], nextCursor: null }) })
    renderAt('/quan-tri/cms/khoa-hoc')
    expect(await screen.findByRole('link', { name: 'IELTS cơ bản' })).toHaveAttribute('href', '/quan-tri/cms/khoa-hoc/7')
    expect(screen.getByText('Nháp')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Tạo khóa học' })).toHaveAttribute('href', '/quan-tri/cms/khoa-hoc/moi')
  })

  test('sửa thông tin khóa ở menu ⋯: chỉ gửi trường đã đổi, báo đã lưu và danh sách hiện tên mới', async () => {
    let current = { ...course, description: 'Mô tả cũ' }
    const sent: unknown[] = []
    mockApi({
      ...base(['cms.content', 'cms.manage']),
      '/api/admin/cms/courses?limit=20&page=1': () => json(200, { data: [current], nextCursor: null }),
      '/api/admin/cms/courses/7': (body, init) => {
        sent.push([init?.method, body])
        current = { ...current, ...(body as object) }
        return json(200, current)
      },
    })
    renderAt('/quan-tri/cms/khoa-hoc')
    await userEvent.click(await screen.findByRole('button', { name: 'Thao tác khóa IELTS cơ bản' }))
    await userEvent.click(screen.getByRole('menuitem', { name: 'Sửa thông tin' }))
    const dialog = within(await screen.findByRole('dialog'))
    expect(dialog.getByLabelText(/Mô tả/)).toHaveValue('Mô tả cũ')
    expect(dialog.getByRole('button', { name: 'Lưu' })).toBeDisabled()
    const title = dialog.getByLabelText(/Tên khóa học/)
    await userEvent.clear(title)
    await userEvent.click(dialog.getByRole('button', { name: 'Lưu' }))
    expect(await dialog.findByText('Vui lòng nhập tên khóa học')).toBeInTheDocument()
    expect(sent).toEqual([])
    await userEvent.type(title, 'IELTS mới')
    await userEvent.click(dialog.getByRole('button', { name: 'Lưu' }))
    expect(await screen.findByText('Đã lưu khóa “IELTS mới”.')).toBeInTheDocument()
    expect(sent).toEqual([['PATCH', { title: 'IELTS mới' }]])
    expect(await screen.findByRole('link', { name: 'IELTS mới' })).toBeInTheDocument()
  })

  test('lỗi mạng khi tải danh sách có nút Thử lại', async () => {
    let n = 0
    mockApi({
      ...base(['cms.content', 'cms.manage']),
      '/api/admin/cms/courses?limit=20&page=1': () => {
        if (n++ < 3) throw new TypeError('network')
        return json(200, { data: [course], nextCursor: null })
      },
    })
    renderAt('/quan-tri/cms/khoa-hoc')
    await userEvent.click(await screen.findByRole("button", { name: "Thử lại" }, { timeout: 5000 }))
    expect(await screen.findByRole('link', { name: 'IELTS cơ bản' })).toBeInTheDocument()
  })

  test('tạo khóa: kiểm tra slug phía trước, 409 hiện tại ô, thành công hiện bản nháp', async () => {
    let status = 409
    const bodies: unknown[] = []
    mockApi({
      ...base(['cms.content', 'cms.manage']),
      '/api/admin/cms/courses': (b) => {
        bodies.push(b)
        return status === 409 ? err(409, 'slug_taken', 'Slug đã tồn tại', { slug: 'Slug đã tồn tại' }) : json(201, course)
      },
    })
    renderAt('/quan-tri/cms/khoa-hoc/moi')
    await userEvent.type(await screen.findByLabelText('Tên khóa học *'), 'IELTS cơ bản')
    await userEvent.type(screen.getByLabelText('Slug *'), 'Sai Slug')
    await userEvent.click(screen.getByRole('button', { name: 'Tạo bản nháp' }))
    expect(await screen.findByText('Chỉ gồm chữ thường, số và dấu gạch ngang')).toBeInTheDocument()
    expect(bodies).toHaveLength(0)

    await userEvent.clear(screen.getByLabelText('Slug *'))
    await userEvent.type(screen.getByLabelText('Slug *'), 'ielts')
    await userEvent.click(screen.getByRole('button', { name: 'Tạo bản nháp' }))
    expect(await screen.findByText('Slug đã tồn tại')).toBeInTheDocument()

    status = 201
    await userEvent.click(screen.getByRole('button', { name: 'Tạo bản nháp' }))
    expect(await screen.findByRole('heading', { name: 'Đã tạo khóa học' })).toBeInTheDocument()
    expect(bodies.at(-1)).toEqual({ slug: 'ielts', title: 'IELTS cơ bản' })
    expect(screen.getByRole('link', { name: 'Soạn nội dung' })).toHaveAttribute('href', '/quan-tri/cms/khoa-hoc/7')
  })

  test('cây nội dung: thêm cấp độ, xuất bản bài, xóa cần xác nhận, 403 báo không có quyền', async () => {
    const posts: Record<string, unknown> = {}
    let deleteStatus = 204
    mockApi({
      ...base(['cms.content', 'cms.manage']),
      '/api/admin/cms/courses/7': () => json(200, tree),
      '/api/admin/cms/courses/7/levels': (b) => ((posts.level = b), json(201, {})),
      '/api/admin/cms/lessons/30/publish': () => ((posts.published = true), json(200, {})),
      '/api/admin/cms/lessons/30': () => (deleteStatus === 204 ? json(204) : err(403, 'forbidden', 'x')),
    })
    renderAt('/quan-tri/cms/khoa-hoc/7')
    expect(await screen.findByText('Sơ cấp')).toBeInTheDocument()
    expect(screen.getByText('Bài 1')).toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: 'Thêm cấp độ' }))
    await userEvent.type(screen.getByLabelText('Mã cấp độ'), 'A2')
    await userEvent.type(screen.getByLabelText('Tên cấp độ'), 'Cơ bản')
    await userEvent.click(screen.getAllByRole('button', { name: 'Thêm cấp độ' }).at(-1)!)
    await waitFor(() => expect(posts.level).toEqual({ code: 'A2', title: 'Cơ bản' }))

    await pick('Bài 1', 'Xuất bản')
    await waitFor(() => expect(posts.published).toBe(true))

    deleteStatus = 403
    await pick('Bài 1', 'Xóa')
    await userEvent.click(screen.getByRole('button', { name: 'Xác nhận xóa' }))
    expect(await screen.findByText('Bạn không có quyền thực hiện thao tác này.')).toBeInTheDocument()
  })

  test('chỉnh sửa bài giảng: PATCH một phần theo thẻ, xuất bản chuyển sang màn kết quả', async () => {
    const bodies: unknown[] = []
    let published = false
    mockApi({
      ...base(['cms.content', 'cms.manage']),
      '/api/admin/cms/courses/7': () => json(200, tree),
      '/api/admin/cms/lessons/30': (b) => (bodies.push(b), json(200, lesson)),
      '/api/admin/cms/lessons/30/publish': () => ((published = true), json(200, {})),
    })
    const router = renderAt('/quan-tri/cms/khoa-hoc/7/bai-giang/30')
    expect(await screen.findByRole('navigation', { name: 'Đường dẫn' })).toHaveTextContent('Chào hỏi')
    const title = screen.getByLabelText('Tiêu đề')
    await userEvent.clear(title)
    await userEvent.type(title, 'Bài một')
    await userEvent.click(screen.getByRole('button', { name: 'Lưu bài giảng' }))
    await waitFor(() => expect(bodies[0]).toEqual({ title: 'Bài một', type: 'VOCABULARY', durationSec: 120 }))
    await userEvent.click(screen.getByRole('button', { name: 'Lưu video' }))
    await waitFor(() => expect(bodies[1]).toEqual({ videoRef: 'abc' }))

    await userEvent.click(screen.getByRole('button', { name: 'Xuất bản bài giảng' }))
    expect(await screen.findByRole('heading', { name: 'Đã xuất bản bài giảng' })).toBeInTheDocument()
    expect(published).toBe(true)
    expect(router.state.location.pathname).toBe('/quan-tri/cms/khoa-hoc/7/bai-giang/30/da-xuat-ban')
    expect(screen.getByRole('link', { name: 'Về nội dung khóa' })).toHaveAttribute('href', '/quan-tri/cms/khoa-hoc/7')
  })

  test('cấu hình học tuần tự và bài thi: kiểm tra phía trước, PATCH đúng body, 400 hiện thông báo', async () => {
    const bodies: unknown[] = []
    let fail = true
    mockApi({
      ...base(['cms.content', 'cms.manage']),
      '/api/admin/cms/courses/7': (b, init) => (init?.method === 'PATCH' ? ((bodies.push(b)), fail ? err(400, 'validation', 'Dữ liệu không hợp lệ') : json(200, course)) : json(200, tree)),
    })
    renderAt('/quan-tri/cms/khoa-hoc/7/cau-hinh')
    const pct = await screen.findByLabelText('Ngưỡng mở kiểm tra cuối khóa')
    await userEvent.clear(pct)
    await userEvent.type(pct, '150')
    await userEvent.click(screen.getByRole('button', { name: 'Lưu cấu hình' }))
    expect(await screen.findByText('Ngưỡng mở kiểm tra cuối khóa từ 0 đến 100')).toBeInTheDocument()
    expect(bodies).toHaveLength(0)

    await userEvent.clear(pct)
    await userEvent.type(pct, '60')
    await userEvent.click(screen.getByRole('button', { name: 'Lưu cấu hình' }))
    expect(await screen.findByText('Dữ liệu không hợp lệ')).toBeInTheDocument()

    fail = false
    await userEvent.click(screen.getByRole('button', { name: 'Lưu cấu hình' }))
    expect(await screen.findByText('Đã lưu cấu hình.')).toBeInTheDocument()
    expect(bodies.at(-1)).toEqual({ examUnlockPercent: 60 })
  })

  test('bấm Chỉnh sửa bài giảng ở cây khóa học mở popup toàn màn hình không chuyển trang', async () => {
    mockApi({
      ...base(['cms.content', 'cms.manage']),
      '/api/admin/cms/courses/7': () => json(200, tree),
      '/api/admin/cms/lessons/30/glossary': () => json(200, []),
      '/api/admin/cms/lessons/30/publish': () => json(200, {}),
    })
    const router = renderAt('/quan-tri/cms/khoa-hoc/7')
    await screen.findByText('Bài 1')
    await pick('Bài 1', 'Sửa')
    const dialog = await screen.findByRole('dialog', { name: 'Chỉnh sửa bài giảng' })
    expect(dialog).toBeInTheDocument()
    expect(router.state.location.pathname).toBe('/quan-tri/cms/khoa-hoc/7')

    await userEvent.click(screen.getByRole('button', { name: 'Xuất bản bài giảng' }))
    expect(router.state.location.pathname).toBe('/quan-tri/cms/khoa-hoc/7')

    await userEvent.click(screen.getByRole('button', { name: 'Đóng popup chỉnh sửa bài giảng' }))
    expect(screen.queryByRole('dialog', { name: 'Chỉnh sửa bài giảng' })).toBeNull()
  })

  test('chuyển qua lại giữa Ngân hàng câu hỏi và Khóa học không đụng cache dẫn tới màn lỗi', async () => {
    mockApi({
      ...base(['cms.content', 'cms.manage']),
      '/api/admin/cms/courses?limit=100': () => json(200, { data: [course], nextCursor: null }),
      '/api/admin/cms/courses?limit=20&page=1': () => json(200, { data: [course], nextCursor: null }),
    })
    const router = renderAt('/quan-tri/cms/ngan-hang')
    expect(await screen.findByRole('heading', { name: 'Ngân hàng câu hỏi' })).toBeInTheDocument()
    expect(await screen.findByRole('button', { name: /^IELTS cơ bản/ })).toBeInTheDocument()

    await act(() => router.navigate('/quan-tri/cms/khoa-hoc'))
    expect(await screen.findByRole('heading', { name: 'Khóa học' })).toBeInTheDocument()
    expect(await screen.findByRole('link', { name: 'IELTS cơ bản' })).toBeInTheDocument()

    await act(() => router.navigate('/quan-tri/cms/ngan-hang'))
    expect(await screen.findByRole('heading', { name: 'Ngân hàng câu hỏi' })).toBeInTheDocument()
    expect(await screen.findByRole('button', { name: /^IELTS cơ bản/ })).toBeInTheDocument()
  })

  test('popup Chỉnh sửa bài giảng hiển thị bộ bài tập gắn kèm, cho gỡ bài và tạo nhanh bộ mới', async () => {
    const patchBodies: unknown[] = []
    let createdBody: unknown
    mockApi({
      ...base(['cms.content', 'cms.manage']),
      '/api/admin/cms/courses/7': () => json(200, tree),
      '/api/admin/cms/lessons/30/glossary': () => json(200, []),
      '/api/admin/cms/topics/20/banks': (b, init) => {
        if (init?.method === 'POST') {
          createdBody = b
          return json(201, { id: 88, topicId: 20, lessonId: 30, title: 'Bài tập mới', isTrial: false, status: 'DRAFT', questionCount: 0, timeLimitSec: null, mode: 'PRACTICE', purpose: 'COURSE', playbackMode: 'FREE', playLimit: null })
        }
        return json(200, [
          { id: 55, topicId: 20, lessonId: 30, title: 'Bài tập Bài 1', isTrial: false, status: 'DRAFT', questionCount: 3, timeLimitSec: null, mode: 'PRACTICE', purpose: 'COURSE', playbackMode: 'FREE', playLimit: null },
        ])
      },
      '/api/admin/cms/banks/55': (b, init) => {
        if (init?.method === 'PATCH') patchBodies.push(b)
        return json(200, { id: 55, topicId: 20, lessonId: null, title: 'Bài tập Bài 1', isTrial: false, status: 'DRAFT', questionCount: 3, timeLimitSec: null, mode: 'PRACTICE', purpose: 'COURSE', playbackMode: 'FREE', playLimit: null })
      },
      '/api/admin/cms/banks/88': () => json(200, { bank: { id: 88, topicId: 20, lessonId: 30, title: 'Bài tập mới', isTrial: false, status: 'DRAFT', questionCount: 0, timeLimitSec: null, mode: 'PRACTICE', purpose: 'COURSE', playbackMode: 'FREE', playLimit: null }, questions: [], groups: [], topicLessons: [{ id: 30, title: 'Bài 1' }] }),
      '/api/admin/cms/grammar-elements': () => json(200, []),
    })
    const router = renderAt('/quan-tri/cms/khoa-hoc/7')
    await screen.findByText('Bài 1')
    await pick('Bài 1', 'Sửa')

    expect(await screen.findByText('Bài tập Bài 1')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Soạn câu' })).toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: 'Thao tác Bài tập Bài 1' }))
    await userEvent.click(screen.getByRole('menuitem', { name: 'Gỡ khỏi bài' }))
    await waitFor(() => expect(patchBodies).toEqual([{ clearLesson: true }]))

    await userEvent.click(screen.getByRole('button', { name: 'Tạo bộ bài tập' }))
    const titleInput = screen.getByLabelText('Tên bộ bài tập')
    await userEvent.clear(titleInput)
    await userEvent.type(titleInput, 'Bài tập mới')
    await userEvent.click(within(screen.getByRole('dialog', { name: 'Tạo bộ bài tập' })).getByRole('button', { name: 'Tạo & soạn' }))
    await waitFor(() => expect(createdBody).toEqual({ title: 'Bài tập mới', lessonId: 30, mode: 'PRACTICE', playbackMode: 'FREE', isTrial: false }))
    await waitFor(() => expect(router.state.location.search).toBe('?bo=88'))
    expect(await screen.findByRole('dialog', { name: 'Soạn câu hỏi' })).toBeInTheDocument()
  })

  test('sửa chủ đề: kỹ năng hiện tiếng Việt, chọn "Không chọn" thì gỡ kỹ năng đã gắn', async () => {
    const sent: unknown[] = []
    mockApi({
      ...base(['cms.content', 'cms.manage']),
      '/api/admin/cms/courses/7': () => json(200, tree),
      '/api/admin/cms/topics/20': (body) => {
        sent.push(body)
        return json(200, tree.levels[0].topics[0].topic)
      },
    })
    renderAt('/quan-tri/cms/khoa-hoc/7')
    await screen.findByText('Chào hỏi')
    await pick('Chào hỏi', 'Sửa')
    const skill = screen.getByLabelText('Kỹ năng')
    expect(within(skill).getAllByRole('option').map((o) => o.textContent)).toEqual(['Không chọn', 'Nghe (Listening)', 'Đọc (Reading)', 'Viết (Writing)', 'Nói (Speaking)', 'Ngữ pháp & Từ vựng'])
    await userEvent.selectOptions(skill, 'Không chọn')
    await userEvent.click(screen.getByRole('button', { name: 'Lưu chủ đề' }))
    await waitFor(() => expect(sent).toEqual([{ title: 'Chào hỏi', isFreeTrial: false, clearSkill: true }]))
  })

  test.each([
    [['cms.content'], false],
    [['cms.content', 'cms.manage'], true],
  ])('D-260: quyền %j thì ô học thử hiện = %s, nhãn học thử luôn hiện', async (perms, allowed) => {
    const sent: unknown[] = []
    const topic = { ...tree.levels[0].topics[0].topic, isFreeTrial: true }
    const save = (body: unknown) => {
      sent.push(body)
      return json(200, topic)
    }
    mockApi({
      ...base(perms),
      '/api/admin/cms/courses/7': () => json(200, { ...tree, levels: [{ ...tree.levels[0], topics: [{ ...tree.levels[0].topics[0], topic }] }] }),
      '/api/admin/cms/topics/20': save,
      '/api/admin/cms/levels/10/topics': save,
    })
    renderAt('/quan-tri/cms/khoa-hoc/7')
    await screen.findByText('Chào hỏi')
    expect(screen.getByText(/Học thử · 2 bài/)).toBeInTheDocument()
    await pick('Chào hỏi', 'Sửa')
    expect(!!screen.queryByLabelText('Học thử miễn phí')).toBe(allowed)
    await userEvent.click(screen.getByRole('button', { name: 'Lưu chủ đề' }))
    await waitFor(() => expect(sent).toHaveLength(1))
    await userEvent.click(screen.getByRole('button', { name: 'Thêm chủ đề' }))
    const name = screen.getAllByLabelText('Tên chủ đề').at(-1)!
    await userEvent.type(name, 'Mới')
    expect(!!within(name.closest('form')!).queryByLabelText('Học thử miễn phí')).toBe(allowed)
    await userEvent.click(within(name.closest('form')!).getByRole('button', { name: 'Thêm chủ đề' }))
    await waitFor(() => expect(sent).toHaveLength(2))
    for (const body of sent) expect(Object.keys(body as object).includes('isFreeTrial')).toBe(allowed)
  })

  test('cây nội dung cho ẩn/hiện bài tập dưới từng bài giảng và lọc theo loại bài giảng', async () => {
    mockApi({
      ...base(['cms.content', 'cms.manage']),
      '/api/admin/cms/courses/7': () => json(200, tree),
      '/api/admin/cms/topics/20/banks': () =>
        json(200, [
          { id: 55, topicId: 20, lessonId: 30, title: 'Bài tập Bài 1', isTrial: false, status: 'DRAFT', questionCount: 3, timeLimitSec: null, mode: 'PRACTICE', purpose: 'COURSE', playbackMode: 'FREE', playLimit: null },
        ]),
    })
    renderAt('/quan-tri/cms/khoa-hoc/7')
    await screen.findByText('Bài 1')
    expect(screen.queryByRole('button', { name: 'Soạn câu' })).toBeNull()

    await pick('Bài 1', /Bài tập \(1\)/)
    expect(await screen.findByRole('button', { name: 'Soạn câu' })).toBeInTheDocument()

    await pick('Bài 1', 'Ẩn bài tập') // nhãn đổi theo trạng thái mở
    expect(screen.queryByRole('button', { name: 'Soạn câu' })).toBeNull()

    await userEvent.selectOptions(screen.getByLabelText('Loại bài'), 'SKILLS')
    expect(screen.queryByText('Bài 1')).toBeNull()
    expect(screen.getByText('Bài 2')).toBeInTheDocument()
  })
})
