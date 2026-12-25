import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../../../lib/api'
import { apiError, auth, json, mockApi, renderAt } from '../../../../testUtils'
import { staffGroups } from '../../menu'

const base = (list: string[]) => ({ '/api/auth/refresh': () => json(200, auth), '/api/me/permissions': () => json(200, { permissions: list }) })
const C = '/api/admin/cms'
const course = (id: number, title: string) => ({ id, slug: `c${id}`, title, description: null, targetType: null, status: 'PUBLISHED', sequential: true, lessonCompletePercent: 80, examUnlockPercent: 70, examRetakes: 0, deliveryMode: 'SELF_PACED' })
const tree = (id: number, topicId: number, title: string) => ({ course: course(id, 'x'), levels: [{ level: { id: id * 10, title: 'Sơ cấp' }, topics: [{ topic: { id: topicId, title }, lessons: [] }] }] })
const detail = (over: object = {}) => ({
  id: 99, title: 'Đề A', description: null, skill: 'GRAMMAR', level: null, status: 'DRAFT', mode: 'PRACTICE', timeLimitSec: null, isTrial: false,
  thumbnailAssetId: null, thumbnailUrl: null, questionCount: 0, courses: [{ id: 7, title: 'IELTS A' }], topics: [], ...over,
})
const env = (extra: Record<string, (b: unknown) => Response> = {}) =>
  mockApi({
    ...base(['cms.content', 'cms.manage']),
    [`${C}/courses?limit=100`]: () => json(200, { data: [course(7, 'IELTS A'), course(8, 'IELTS B')], nextCursor: null }),
    [`${C}/courses/7`]: () => json(200, tree(7, 20, 'Chào hỏi')),
    [`${C}/courses/8`]: () => json(200, tree(8, 30, 'Du lịch')),
    ...extra,
  })
const NEW = '/quan-tri/cms/luyen-tap/moi'
// Mở combobox rồi chọn option theo tên.
const pickOpt = async (box: string, name: string) => {
  await userEvent.click(await screen.findByRole('combobox', { name: box }))
  await userEvent.click(await screen.findByRole('option', { name: new RegExp(name) }))
}

beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

describe('CMS đề luyện tập', () => {
  test('menu chỉ hiện mục Luyện tập khi có quyền cms.content', () => {
    const items = (p: string[]) => staffGroups(new Set(p)).flatMap((g) => g.items.map((i) => i.to))
    expect(items(['cms.content', 'cms.manage'])).toContain('/quan-tri/cms/luyen-tap')
    expect(items(['order.view'])).not.toContain('/quan-tri/cms/luyen-tap')
  })

  test('danh sách trống và có nút tạo', async () => {
    env({ [`${C}/practice-sets?limit=20&page=1`]: () => json(200, { data: [], nextCursor: null }) })
    renderAt('/quan-tri/cms/luyen-tap')
    expect(await screen.findByText('Chưa có đề luyện tập nào.')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Thêm đề' })).toHaveAttribute('href', NEW)
  })

  test('danh sách hiện thẻ và lọc kỹ năng gửi lên máy chủ', async () => {
    const row = { id: 3, title: 'Câu bị động', skill: 'GRAMMAR', level: null, status: 'DRAFT', questionCount: 12, courseCount: 1, topicCount: 3, thumbnailUrl: null, isTrial: false, mode: 'PRACTICE' }
    const calls = env({ [`${C}/practice-sets?limit=20&page=1`]: () => json(200, { data: [row], nextCursor: null }), [`${C}/practice-sets?skill=READING&limit=20&page=1`]: () => json(200, { data: [], nextCursor: null }) })
    renderAt('/quan-tri/cms/luyen-tap')
    expect(await screen.findByText('12 câu · 3 chủ đề')).toBeInTheDocument()
    await userEvent.selectOptions(screen.getByLabelText('Kỹ năng'), 'READING')
    await waitFor(() => expect(calls).toContain(`${C}/practice-sets?skill=READING&limit=20&page=1`))
  })

  test('tạo đề gửi đúng body rồi chuyển sang trang sửa', async () => {
    let body: unknown
    env({ [`${C}/practice-sets`]: (b) => ((body = b), json(201, detail())), [`${C}/practice-sets/99`]: () => json(200, detail()) })
    renderAt(NEW)
    await userEvent.type(await screen.findByLabelText('Tên đề luyện tập'), '  Câu bị động  ')
    await pickOpt('Khóa học', 'IELTS A')
    await userEvent.click(screen.getByRole('radio', { name: 'Ngữ pháp' }))
    await userEvent.type(screen.getByLabelText('Thời gian làm bài (phút, tùy chọn)'), '15')
    await userEvent.click(screen.getByRole('button', { name: 'Lưu nháp' }))
    // tiêu đề tạm lúc đang tải được thay bằng tiêu đề của form: kiểm lại trong waitFor để không giữ node đã gỡ
    await waitFor(() => expect(screen.getByRole('heading', { name: 'Sửa đề luyện tập' })).toBeInTheDocument())
    expect(body).toEqual({ title: 'Câu bị động', skill: 'GRAMMAR', courseIds: [7], topicIds: [], mode: 'PRACTICE', isTrial: false, timeLimitSec: 900 })
  })

  test('D-260: thiếu cms.manage thì ẩn ô học thử và không gửi isTrial', async () => {
    let body: unknown
    env({ ...base(['cms.content']), [`${C}/practice-sets`]: (b) => ((body = b), json(201, detail())), [`${C}/practice-sets/99`]: () => json(200, detail()) })
    renderAt(NEW)
    await userEvent.type(await screen.findByLabelText('Tên đề luyện tập'), 'Đề mới')
    await pickOpt('Khóa học', 'IELTS A')
    await userEvent.click(screen.getByRole('radio', { name: 'Ngữ pháp' }))
    expect(screen.queryByLabelText('Cho học thử')).not.toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Lưu nháp' }))
    await waitFor(() => expect(body).toEqual({ title: 'Đề mới', skill: 'GRAMMAR', courseIds: [7], topicIds: [], mode: 'PRACTICE' }))
  })

  test('sửa đề: để trống mô tả, trình độ, thời gian thì gửi cờ clear và không gửi giá trị', async () => {
    let body: Record<string, unknown> = {}
    const full = detail({ description: 'Mô tả cũ', level: 'B1', timeLimitSec: 600 })
    env({ [`${C}/practice-sets/99`]: (b) => (b ? ((body = b as typeof body), json(200, full)) : json(200, full)) })
    renderAt('/quan-tri/cms/luyen-tap/99')
    await userEvent.clear(await screen.findByLabelText('Mô tả ngắn (tùy chọn)'))
    await userEvent.selectOptions(screen.getByLabelText('Trình độ (tùy chọn)'), '')
    await userEvent.clear(screen.getByLabelText('Thời gian làm bài (phút, tùy chọn)'))
    await userEvent.click(screen.getByRole('button', { name: 'Lưu nháp' }))
    await waitFor(() => expect(body.clearDescription).toBe(true))
    expect(body).toMatchObject({ clearLevel: true, clearTimeLimit: true })
    expect(body).not.toHaveProperty('description')
    expect(body).not.toHaveProperty('level')
    expect(body).not.toHaveProperty('timeLimitSec')
  })

  test('thiếu trường bắt buộc thì báo lỗi và không gửi', async () => {
    const calls = env()
    renderAt(NEW)
    await userEvent.click(await screen.findByRole('button', { name: 'Lưu nháp' }))
    expect(await screen.findByText('Chọn ít nhất một khóa học')).toBeInTheDocument()
    expect(screen.getByText('Vui lòng nhập tên đề luyện tập')).toBeInTheDocument()
    expect(screen.getByText('Chọn kỹ năng')).toBeInTheDocument()
    expect(calls.some((c) => c.endsWith('/practice-sets'))).toBe(false)
  })

  test('chưa chọn khóa thì khóa ô chủ đề', async () => {
    env()
    renderAt(NEW)
    expect(await screen.findByPlaceholderText('Chọn khóa học trước để hiện danh sách chủ đề.')).toBeDisabled()
    expect(screen.getByRole('combobox', { name: 'Chủ đề liên quan' })).toBeDisabled()
  })

  test('bỏ khóa thì tự bỏ chủ đề của khóa đó và báo số lượng', async () => {
    env()
    renderAt(NEW)
    await pickOpt('Khóa học', 'IELTS A')
    await pickOpt('Khóa học', 'IELTS B')
    // Danh sách chủ đề chia nhóm theo Khóa › Cấp độ.
    await userEvent.click(await screen.findByRole('combobox', { name: 'Chủ đề liên quan' }))
    expect(await screen.findByText('IELTS A › Sơ cấp')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('option', { name: /Chào hỏi/ }))
    await pickOpt('Chủ đề liên quan', 'Du lịch')
    await userEvent.click(screen.getByRole('button', { name: 'Bỏ IELTS A' }))
    expect(await screen.findByText('Đã bỏ 1 chủ đề không thuộc khóa đã chọn.')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Bỏ Chào hỏi' })).toBeNull()
    expect(screen.getByRole('button', { name: 'Bỏ Du lịch' })).toBeInTheDocument()
  })

  test('lỗi field từ backend gắn vào ô', async () => {
    env({ [`${C}/practice-sets`]: () => apiError(400, 'Dữ liệu không hợp lệ', { title: 'Tên đề đã tồn tại' }) })
    renderAt(NEW)
    await userEvent.type(await screen.findByLabelText('Tên đề luyện tập'), 'A')
    await pickOpt('Khóa học', 'IELTS A')
    await userEvent.click(screen.getByRole('radio', { name: 'Nói' }))
    await userEvent.click(screen.getByRole('button', { name: 'Lưu nháp' }))
    expect(await screen.findByText('Tên đề đã tồn tại')).toBeInTheDocument()
  })

  test('xuất bản đề chưa có câu hỏi hiện thông điệp của backend', async () => {
    env({
      [`${C}/practice-sets/99`]: () => json(200, detail()),
      [`${C}/banks/99/publish`]: () => apiError(400, 'Đề cần ít nhất 1 câu hỏi để xuất bản.'),
    })
    renderAt('/quan-tri/cms/luyen-tap/99')
    await userEvent.click(await screen.findByRole('button', { name: 'Xuất bản đề' }))
    expect(await screen.findByText('Đề cần ít nhất 1 câu hỏi để xuất bản.')).toBeInTheDocument()
  })
})
