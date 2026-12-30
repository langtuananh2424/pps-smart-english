import { fireEvent, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../../lib/api'
import { apiError, auth, json, renderAt } from '../../../testUtils'
import { staffGroups, staffHomePath } from '../menu'
import { fromVn, vnClock, vnDate } from './vnTime'

// FR-ADM-06 (D-262, D-263): ca thi, chấm Viết, Nói, kết quả.
type Call = { method: string; path: string; search: URLSearchParams; body?: Record<string, unknown> }
type Handler = (c: Call) => Response
const page = (data: unknown[]) => json(200, { data, nextCursor: null, total: data.length })

// Khớp "METHOD /đường-dẫn" (bỏ tham số).
function mock(perms: string[], handlers: Record<string, Handler>) {
  const calls: Call[] = []
  vi.stubGlobal('fetch', async (url: string, init?: RequestInit) => {
    const u = new URL(url, 'http://x')
    const c: Call = { method: init?.method ?? 'GET', path: u.pathname.replace('/api', ''), search: u.searchParams, body: init?.body ? JSON.parse(String(init.body)) : undefined }
    if (c.path === '/auth/refresh') return json(200, { ...auth, user: { ...auth.user, role: 'TEACHER' } })
    if (c.path === '/me/permissions') return json(200, { permissions: perms })
    calls.push(c)
    return handlers[`${c.method} ${c.path}`]?.(c) ?? json(404)
  })
  return { calls, writes: () => calls.filter((c) => c.method !== 'GET') }
}

beforeEach(() => setAccessToken(null))
afterEach(() => {
  vi.restoreAllMocks()
  vi.unstubAllGlobals()
  vi.useRealTimers()
})

const banks = [
  { id: 1, title: 'IELTS 1', status: 'PUBLISHED', placementKind: 'IELTS' },
  { id: 2, title: 'Nháp', status: 'DRAFT', placementKind: 'IELTS' },
  { id: 3, title: 'CEFR 1', status: 'PUBLISHED', placementKind: 'CEFR' },
]
const session = {
  id: 3, name: 'Ca tối thứ Sáu', testId: 1, testTitle: 'IELTS 1', url: 'https://x/kiem-tra-dau-vao?link=abc' as string | null, roomUrl: 'https://meet.example.com/ca' as string | null,
  maxUses: 10, usedCount: 4, expiresAt: '2099-01-01T00:00:00Z', closedAt: null as string | null, skillOrder: ['SPEAKING', 'LISTENING', 'READING', 'WRITING'], skills: null as string[] | null, listenLimit: 2, createdAt: '2026-12-25T01:00:00Z',
}
const paperBank = () => json(200, { bank: banks[0], questions: ['SPEAKING', 'LISTENING', 'READING'].map((skill, i) => ({ id: i, skill })) })
const orderNames = (dialog: ReturnType<typeof within>) => within(dialog.getByRole('group', { name: 'Kỹ năng và thứ tự' })).getAllByRole('listitem').map((li) => li.textContent!.replace(/[↑↓]/g, ''))

test('quyền và menu: giáo viên chỉ chấm, không vào ca thi; không còn Link đầu vào', async () => {
  const ops = (p: string[]) => staffGroups(new Set(p)).find((g) => g.id === 'ops')?.items.map((i) => i.label)
  expect(ops(['cms.manage'])).toEqual(['Ca thi'])
  expect(ops(['placement.grade'])).toEqual(['Chấm đầu vào', 'Kết quả đầu vào'])
  expect(staffHomePath(new Set(['class.teach', 'placement.grade']))).toBe('/giang-day')

  const api = mock(['class.teach', 'placement.grade'], {})
  renderAt('/quan-tri/dau-vao/ca-thi')
  expect(await screen.findByRole('heading', { name: 'Không có quyền truy cập' })).toBeInTheDocument()
  expect(api.calls).toHaveLength(0)
})

test.each(['/quan-tri/dau-vao/link', '/quan-tri/dau-vao/link/5'])('đường dẫn cũ %s chuyển về Ca thi', async (path) => {
  mock(['cms.manage'], { 'GET /admin/placement/sessions': () => page([]) })
  const router = renderAt(path)
  expect(await screen.findByRole('heading', { name: 'Ca thi' })).toBeInTheDocument()
  expect(router.state.location.pathname).toBe('/quan-tri/dau-vao/ca-thi')
})

test('người chỉ có cms.manage không vào được màn chấm', async () => {
  const api = mock(['cms.manage'], {})
  renderAt('/quan-tri/dau-vao/cham/9')
  expect(await screen.findByRole('heading', { name: 'Không có quyền truy cập' })).toBeInTheDocument()
  expect(api.calls).toHaveLength(0)
})

test('danh sách ca: số người, trạng thái, chép link, tìm; ca cũ không có nút chép', async () => {
  const u = userEvent.setup()
  const copy = vi.spyOn(navigator.clipboard, 'writeText').mockResolvedValue()
  const api = mock(['cms.manage'], {
    'GET /admin/placement/sessions': () =>
      page([
        session,
        { ...session, id: 4, name: 'Ca đầy', maxUses: 4 },
        { ...session, id: 5, name: 'Ca đóng', closedAt: '2026-12-25T02:00:00Z', url: null },
        { ...session, id: 6, name: 'Ca cũ', expiresAt: '2020-01-01T00:00:00Z', maxUses: 0 },
      ]),
  })
  renderAt('/quan-tri/dau-vao/ca-thi')
  const table = within(await screen.findByRole('table', { name: 'Ca thi' }))
  const row = (name: string) => within(table.getByRole('row', { name: new RegExp(name) }))
  expect(row('Ca tối').getByText('4/10')).toBeInTheDocument()
  expect(row('Ca tối').getByText('Đang mở')).toBeInTheDocument()
  expect(row('Ca tối').getByRole('link', { name: 'Ca tối thứ Sáu' })).toHaveAttribute('href', '/quan-tri/dau-vao/ca-thi/3')
  expect(row('Ca đầy').getByText('Đủ người')).toBeInTheDocument()
  expect(row('Ca đóng').getByText('Đã đóng')).toBeInTheDocument()
  expect(row('Ca đóng').queryByRole('button')).not.toBeInTheDocument()
  expect(row('Ca cũ').getByText('Hết hạn')).toBeInTheDocument()
  expect(row('Ca cũ').getByText('4/không giới hạn')).toBeInTheDocument()
  await u.click(row('Ca tối').getByRole('button', { name: /Chép link/ }))
  expect(copy).toHaveBeenCalledWith(session.url)
  expect(await row('Ca tối').findByText('Đã chép.')).toBeInTheDocument()
  await u.type(screen.getByRole('searchbox', { name: 'Tìm ca' }), 'tối')
  await waitFor(() => expect(api.calls.at(-1)!.search.get('q')).toBe('tối'))
})

test('tạo ca: mặc định 10 người, 30 ngày, đổi thứ tự bằng bàn phím giữ focus, lỗi đúng ô, hiện link', async () => {
  const u = userEvent.setup()
  let fail = true
  const api = mock(['cms.manage'], {
    'GET /admin/placement/sessions': () => page([]),
    'GET /admin/cms/placement/banks': () => json(200, banks),
    'GET /admin/cms/banks/1': paperBank,
    'POST /admin/placement/sessions': () => (fail ? apiError(400, 'Dữ liệu không hợp lệ', { testId: 'Đề không còn xuất bản' }) : json(201, session)),
  })
  renderAt('/quan-tri/dau-vao/ca-thi')
  await u.click(await screen.findByRole('button', { name: 'Tạo ca' }))
  const dialog = within(screen.getByRole('dialog'))
  expect(await dialog.findByLabelText('Số người')).toHaveValue('10')
  expect(dialog.getByText('Bật phòng chờ của Meet hoặc Zoom để gọi từng người.')).toBeInTheDocument()
  expect(dialog.queryByRole('option', { name: 'Nháp' })).not.toBeInTheDocument()
  expect(dialog.getByRole('option', { name: 'CEFR 1 (CEFR)' })).toBeInTheDocument()
  expect(orderNames(dialog)).toEqual(['1. Nói', '2. Nghe', '3. Đọc', '4. Viết', '5. Ngữ pháp'])

  await u.click(dialog.getByRole('button', { name: 'Tạo ca' }))
  expect(dialog.getByText('Nhập tên ca')).toBeInTheDocument()
  expect(dialog.getByText('Chọn đề', { selector: '[role=alert]' })).toBeInTheDocument()
  await u.type(dialog.getByLabelText('Tên ca'), 'Ca A')
  await u.selectOptions(dialog.getByRole('combobox', { name: 'Đề' }), '1')
  // Đề không có Viết: chỉ hiện ba kỹ năng, bật sẵn.
  await waitFor(() => expect(orderNames(dialog)).toEqual(['1. Nói', '2. Nghe', '3. Đọc']))

  const down = dialog.getByRole('button', { name: 'Đưa Nói xuống' })
  down.focus()
  await u.keyboard('{Enter}')
  await u.keyboard('{Enter}')
  expect(down).toHaveFocus()
  expect(dialog.getByText('Nói ở vị trí 3')).toBeInTheDocument()
  expect(dialog.getByRole('button', { name: 'Đưa Nghe lên' })).toHaveAttribute('aria-disabled', 'true')
  await u.type(dialog.getByLabelText('Link phòng họp'), 'https://u:p@meet.example.com')
  await u.click(dialog.getByRole('button', { name: 'Tạo ca' }))
  expect(dialog.getByText('Link phải bắt đầu bằng https://')).toBeInTheDocument()
  expect(api.writes()).toHaveLength(0)
  await u.clear(dialog.getByLabelText('Link phòng họp'))
  await u.click(dialog.getByRole('button', { name: 'Tạo ca' }))
  expect(await dialog.findByText('Đề không còn xuất bản')).toBeInTheDocument()
  expect(dialog.getByLabelText('Tên ca')).toHaveValue('Ca A')
  fail = false
  await u.click(dialog.getByRole('button', { name: 'Tạo ca' }))
  expect(await screen.findByDisplayValue(session.url!)).toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'Chép link' })).toBeInTheDocument()
  const body = api.writes()[1].body!
  expect(body).toMatchObject({ name: 'Ca A', testId: 1, maxUses: 10, roomUrl: null, listenLimit: 1, skillOrder: ['LISTENING', 'READING', 'SPEAKING', 'WRITING'] })
  expect(body).not.toHaveProperty('skills') // không chọn bớt: máy chủ hiểu là đủ
  const days = (Date.parse(body.expiresAt as string) - Date.now()) / 86_400_000
  expect(days).toBeGreaterThan(29.9)
  expect(days).toBeLessThan(30.01)
})

test('giờ Việt Nam: qua nửa đêm UTC vẫn đúng ngày', () => {
  expect([vnDate('2026-12-25T20:00:00Z'), vnClock('2026-12-25T20:00:00Z')]).toEqual(['2026-12-26', '03:00'])
  expect(fromVn('2026-12-26', '03:00').toISOString()).toBe('2026-12-25T20:00:00.000Z')
})

test('chi tiết ca: link, người làm, sửa giữ đề, đóng ca có hỏi lại', async () => {
  const u = userEvent.setup()
  let data = { ...session, expiresAt: '2020-01-01T00:00:00Z' }
  const api = mock(['cms.manage', 'student.view'], {
    'GET /admin/placement/sessions/3': () => json(200, data),
    'GET /admin/placement/sessions/3/attempts': () => page([{ id: 9, fullName: 'Nguyễn An', phoneMasked: '090***4567', startedAt: '2026-12-25T01:00:00Z', status: 'GRADING' }]),
    'PUT /admin/placement/sessions/3': (c) => json(200, (data = { ...data, ...c.body })),
    'POST /admin/placement/sessions/3/close': () => json(200, (data = { ...data, closedAt: '2026-12-25T02:00:00Z' })),
  })
  renderAt('/quan-tri/dau-vao/ca-thi/3')
  expect(await screen.findByDisplayValue(session.url!)).toBeInTheDocument()
  expect(screen.getByRole('link', { name: session.roomUrl! })).toHaveAttribute('rel', 'noopener noreferrer')
  expect(screen.getByText('Nói → Nghe → Đọc → Viết')).toBeInTheDocument()
  expect(await screen.findByRole('link', { name: 'Nguyễn An' })).toHaveAttribute('href', '/quan-tri/dau-vao/ket-qua/9')

  await u.click(screen.getByRole('button', { name: 'Sửa' }))
  const dialog = within(screen.getByRole('dialog'))
  expect(dialog.getByRole('combobox', { name: 'Đề' })).toBeDisabled()
  await u.clear(dialog.getByLabelText('Số người'))
  await u.type(dialog.getByLabelText('Số người'), '3')
  await u.click(dialog.getByRole('button', { name: 'Lưu' }))
  expect(dialog.getByText('Đã có 4 người dùng')).toBeInTheDocument()
  await u.clear(dialog.getByLabelText('Số người'))
  await u.type(dialog.getByLabelText('Số người'), '0')
  await u.clear(dialog.getByLabelText('Số lần nghe'))
  await u.type(dialog.getByLabelText('Số lần nghe'), '11')
  await u.click(dialog.getByRole('button', { name: 'Lưu' }))
  expect(dialog.getByText('Nhập từ 0 đến 10')).toBeInTheDocument()
  await u.clear(dialog.getByLabelText('Số lần nghe'))
  await u.type(dialog.getByLabelText('Số lần nghe'), '3')
  await u.click(dialog.getByRole('button', { name: 'Lưu' }))
  await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
  // Hạn đã qua mà không đổi thì gửi nguyên, không gửi testId.
  expect(api.writes()[0].body).toEqual({ name: session.name, roomUrl: session.roomUrl, maxUses: 0, expiresAt: '2020-01-01T00:00:00Z', skillOrder: ['SPEAKING', 'LISTENING', 'READING', 'WRITING', 'GRAMMAR'], listenLimit: 3 })
  expect(await screen.findByText('3 lần mỗi đoạn')).toBeInTheDocument()

  await u.click(screen.getByRole('button', { name: 'Đóng ca' }))
  expect(api.writes()).toHaveLength(1)
  await u.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Đóng ca' }))
  expect(await screen.findByText('Đã đóng')).toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Đóng ca' })).not.toBeInTheDocument()
})

const sessionMocks = (over: Partial<typeof session> = {}) =>
  mock(['cms.manage'], {
    'GET /admin/placement/sessions': () => page([]),
    'GET /admin/cms/placement/banks': () => json(200, banks),
    'GET /admin/cms/banks/1': paperBank,
    'GET /admin/cms/banks/3': paperBank,
    'GET /admin/placement/sessions/3': () => json(200, { ...session, ...over }),
    'GET /admin/placement/sessions/3/attempts': () => page([]),
    'POST /admin/placement/sessions': () => apiError(400, 'Sai', { skills: 'Đề không có kỹ năng này' }),
    'PUT /admin/placement/sessions/3': () => json(200, session),
  })

test('tạo ca: tắt hết thì không gửi; bật tắt đổi body; đổi đề bật lại hết (D-269)', async () => {
  const u = userEvent.setup()
  const api = sessionMocks()
  renderAt('/quan-tri/dau-vao/ca-thi')
  await u.click(await screen.findByRole('button', { name: 'Tạo ca' }))
  const dialog = within(screen.getByRole('dialog'))
  await dialog.findByRole('option', { name: /IELTS 1/ })
  expect(dialog.queryByRole('checkbox')).not.toBeInTheDocument()
  await u.type(dialog.getByLabelText('Tên ca'), 'Ca A')
  await u.selectOptions(dialog.getByRole('combobox', { name: 'Đề' }), '1')
  await dialog.findByRole('checkbox', { name: 'Nói' })
  for (const name of ['Nói', 'Nghe', 'Đọc']) await u.click(dialog.getByRole('checkbox', { name }))
  await u.click(dialog.getByRole('button', { name: 'Tạo ca' }))
  expect(dialog.getByText('Chọn ít nhất 1 kỹ năng')).toBeInTheDocument()
  expect(api.writes()).toHaveLength(0)
  await u.selectOptions(dialog.getByRole('combobox', { name: 'Đề' }), '3')
  await waitFor(() => expect(dialog.getAllByRole('checkbox')).toHaveLength(3))
  for (const box of dialog.getAllByRole('checkbox')) expect(box).toBeChecked()
  await u.click(dialog.getByRole('checkbox', { name: 'Nghe' }))
  await u.click(dialog.getByRole('button', { name: 'Tạo ca' }))
  expect(await dialog.findByText('Đề không có kỹ năng này')).toBeInTheDocument()
  expect(api.writes()[0].body).toMatchObject({ testId: 3, skills: ['SPEAKING', 'READING'] })
})

test('sửa ca: theo kỹ năng của ca, bật tắt rồi trả lại thì không hỏi bỏ thay đổi (D-269)', async () => {
  const u = userEvent.setup()
  const confirm = vi.spyOn(window, 'confirm').mockReturnValue(false)
  const api = sessionMocks({ skills: ['READING', 'SPEAKING'] })
  renderAt('/quan-tri/dau-vao/ca-thi/3')
  expect(await screen.findByText('Nói → Đọc')).toBeInTheDocument()
  await u.click(screen.getByRole('button', { name: 'Sửa' }))
  const dialog = within(screen.getByRole('dialog'))
  const listening = await dialog.findByRole('checkbox', { name: 'Nghe' })
  expect(listening).not.toBeChecked()
  expect(dialog.getByRole('checkbox', { name: 'Nói' })).toBeChecked()
  expect(dialog.getByText('Chỉ áp cho người bắt đầu sau khi lưu.', { exact: true })).toBeInTheDocument()
  await u.click(listening)
  await u.click(listening)
  await u.click(dialog.getByRole('button', { name: 'Hủy' }))
  expect(confirm).not.toHaveBeenCalled()
  await u.click(screen.getByRole('button', { name: 'Sửa' }))
  await u.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Lưu' }))
  await waitFor(() => expect(api.writes()).toHaveLength(1))
  expect(api.writes()[0].body).not.toHaveProperty('skills') // không đổi thì giữ
})

test('kết quả lượt chỉ làm một số kỹ năng (D-269)', async () => {
  mock(['student.view'], { 'GET /admin/placement/results/9': () => json(200, { ...detail, status: 'DONE', pendingSkills: [], partial: true }) })
  renderAt('/quan-tri/dau-vao/ket-qua/9')
  expect(await screen.findByText('Chỉ làm một số kỹ năng')).toBeInTheDocument()
})

test('ca cũ không chép lại được link', async () => {
  mock(['cms.manage'], { 'GET /admin/placement/sessions/3': () => json(200, { ...session, url: null }), 'GET /admin/placement/sessions/3/attempts': () => page([]) })
  renderAt('/quan-tri/dau-vao/ca-thi/3')
  expect(await screen.findByText('Ca cũ, không chép lại được. Tạo ca mới.')).toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Chép link' })).not.toBeInTheDocument()
})

const paper = {
  attemptId: 9, fullName: 'Nguyễn An', phoneMasked: '090***4567', phone: '0901234567', testTitle: 'IELTS 1', sessionId: 3, sessionName: 'Ca tối', submittedAt: '2026-12-25T02:00:00Z', holder: null as { id: number; name: string } | null,
  mine: false, band: null as number | null, gradedAt: null, comment: null as string | null, canGrade: true, canRelease: false,
  skills: { READING: { correct: 3, total: 4, percent: 75, band: 5, level: null } },
  writing: { questions: [{ id: 1, prompt: 'Describe the chart', promptHtml: null, payload: null, media: [], text: 'Line one\n<img src=x onerror=alert(1)>', wordCount: 3 }] },
}
const held = { ...paper, holder: { id: 1, name: 'Cô Hà' }, mine: true, canRelease: true }

test('danh sách chờ chấm: lọc trạng thái, ca; hiện người giữ, tên ca', async () => {
  const u = userEvent.setup()
  const api = mock(['placement.grade'], {
    'GET /admin/placement/grading': () => page([{ ...paper, holder: { id: 7, name: 'Thầy Nam' } }]),
    'GET /admin/placement/sessions': () => page([session]),
  })
  renderAt('/quan-tri/dau-vao/cham')
  const table = within(await screen.findByRole('table', { name: 'Bài chờ chấm' }))
  expect(table.getByText('Thầy Nam')).toBeInTheDocument()
  expect(table.getByText('Đang chấm')).toBeInTheDocument()
  expect(table.getByRole('link', { name: /Nguyễn An/ })).toHaveAttribute('href', '/quan-tri/dau-vao/cham/9')
  expect(table.getByText('Ca tối')).toBeInTheDocument()
  await screen.findByRole('option', { name: 'Ca tối thứ Sáu' })
  await u.selectOptions(screen.getByRole('combobox', { name: 'Ca' }), '3')
  await u.selectOptions(screen.getByRole('combobox', { name: 'Trạng thái' }), 'WAITING')
  await waitFor(() => {
    const q = api.calls.filter((c) => c.path === '/admin/placement/grading').at(-1)!.search
    expect([q.get('sessionId'), q.get('status')]).toEqual(['3', 'WAITING'])
  })
})

test('nhận chấm, lưu điểm; bài viết là chữ thuần giữ xuống dòng', async () => {
  const u = userEvent.setup()
  let data: typeof paper = paper
  const api = mock(['placement.grade'], {
    'GET /admin/placement/grading/9': () => json(200, data),
    'POST /admin/placement/grading/9/claim': () => ((data = held), json(200, {})),
    'PUT /admin/placement/grading/9/writing': (c) => ((data = { ...held, band: c.body!.band as number, comment: c.body!.comment as string }), json(200, {})),
  })
  renderAt('/quan-tri/dau-vao/cham/9')
  const answer = await screen.findByRole('region', { name: 'Bài viết 1' })
  expect(answer).toHaveTextContent('<img src=x onerror=alert(1)>')
  expect(answer.querySelector('img')).toBeNull()
  expect(within(answer).getByText(/Line one/)).toHaveClass('whitespace-pre-wrap')
  expect(within(answer).getByText('3 từ')).toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Lưu điểm' })).not.toBeInTheDocument()
  await u.click(screen.getByRole('button', { name: 'Nhận chấm' }))
  await u.click(await screen.findByRole('button', { name: 'Lưu điểm' }))
  expect(screen.getByRole('alert')).toHaveTextContent('Chọn band')
  await u.selectOptions(screen.getByRole('combobox', { name: 'Band' }), '6.5')
  await u.type(screen.getByRole('textbox', { name: 'Nhận xét' }), 'Tốt')
  await u.click(screen.getByRole('button', { name: 'Lưu điểm' }))
  expect(await screen.findByText('Đã lưu.')).toBeInTheDocument()
  expect(api.writes().at(-1)!.body).toEqual({ band: 6.5, comment: 'Tốt' })
  expect(screen.getByRole('textbox', { name: 'Nhận xét' })).toHaveValue('Tốt')
  expect(screen.getByRole('button', { name: 'Nhả bài' })).toBeInTheDocument()
})

test('người khác đang giữ: chỉ đọc, hiện tên; nhận trùng thì báo lỗi', async () => {
  const u = userEvent.setup()
  let data: typeof paper = paper
  mock(['placement.grade'], {
    'GET /admin/placement/grading/9': () => json(200, data),
    'POST /admin/placement/grading/9/claim': () => ((data = { ...paper, holder: { id: 7, name: 'Thầy Nam' } }), apiError(409, 'Bài đã có người nhận')),
  })
  renderAt('/quan-tri/dau-vao/cham/9')
  await u.click(await screen.findByRole('button', { name: 'Nhận chấm' }))
  expect(await screen.findByText('Bài đã có người nhận')).toBeInTheDocument()
  expect(await screen.findByText(/Thầy Nam đang giữ bài này/)).toBeInTheDocument()
  expect(screen.queryByRole('textbox')).not.toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Nhận chấm' })).not.toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Nhả bài' })).not.toBeInTheDocument()
})

test('tự làm mới 10 giây không mất chữ đang gõ; lỗi làm mới giữ màn; rời trang thì hỏi', async () => {
  vi.useFakeTimers({ shouldAdvanceTime: true })
  const u = userEvent.setup({ advanceTimers: vi.advanceTimersByTime })
  let reads = 0
  let broken = false
  mock(['placement.grade'], {
    'GET /admin/placement/grading/9': () => {
      reads++
      return broken ? apiError(500, 'x') : json(200, { ...held, comment: `máy chủ ${reads}` })
    },
    'GET /admin/placement/grading': () => page([]),
    'GET /admin/placement/sessions': () => page([]),
  })
  const router = renderAt('/quan-tri/dau-vao/cham/9')
  const box = await screen.findByRole('textbox', { name: 'Nhận xét' })
  await u.clear(box)
  await u.type(box, 'đang gõ')
  const before = reads
  await vi.advanceTimersByTimeAsync(10_500)
  expect(reads).toBeGreaterThan(before)
  expect(screen.getByRole('textbox', { name: 'Nhận xét' })).toHaveValue('đang gõ')
  broken = true
  await vi.advanceTimersByTimeAsync(30_000)
  expect(screen.getByRole('textbox', { name: 'Nhận xét' })).toHaveValue('đang gõ')

  const confirm = vi.spyOn(window, 'confirm').mockReturnValue(false)
  await router.navigate('/quan-tri/dau-vao/cham')
  expect(confirm).toHaveBeenCalled()
  expect(router.state.location.pathname).toBe('/quan-tri/dau-vao/cham/9')
})

test('D-268: đề CEFR nhập Điểm (%) nguyên 0–100, gửi percent, hiện kèm trình độ; 0% là đã chấm', async () => {
  const u = userEvent.setup()
  let data: object = { ...held, kind: 'CEFR', percent: null, level: null }
  const api = mock(['placement.grade'], {
    'GET /admin/placement/grading/9': () => json(200, data),
    'PUT /admin/placement/grading/9/writing': (c) => ((data = { ...held, kind: 'CEFR', percent: c.body!.percent, level: 'B1' }), json(200, {})),
  })
  renderAt('/quan-tri/dau-vao/cham/9')
  const input = await screen.findByRole('spinbutton', { name: 'Điểm (%)' })
  expect(screen.queryByRole('combobox', { name: 'Band' })).not.toBeInTheDocument()
  for (const bad of ['', '101', '7.5']) {
    fireEvent.change(input, { target: { value: bad } })
    await u.click(screen.getByRole('button', { name: 'Lưu điểm' }))
    expect(screen.getByRole('alert')).toHaveTextContent('Nhập số nguyên 0–100')
  }
  expect(api.writes()).toHaveLength(0)
  fireEvent.change(input, { target: { value: '0' } })
  await u.click(screen.getByRole('button', { name: 'Lưu điểm' }))
  expect(await screen.findByText('0% · B1')).toBeInTheDocument()
  expect(screen.getByText('Đã chấm')).toBeInTheDocument()
  expect(api.writes()[0].body).toEqual({ percent: 0, comment: '' })
})

const detail = {
  id: 9, fullName: 'Nguyễn An', phone: '0901234567', testId: 1, testTitle: 'IELTS 1', kind: 'IELTS', guest: true, status: 'GRADING',
  startedAt: '2026-12-25T01:00:00Z', submittedAt: '2026-12-25T01:30:00Z', overallBand: null, overallLevel: null, skills: {},
  session: { id: 3, name: 'Ca tối' }, pendingSkills: ['WRITING'], manualSkills: { WRITING: { band: null, comment: null } },
}

test('kết quả: mã dự thi, điểm và nhận xét; ca bấm được khi có cms.manage; không còn gỡ chỗ', async () => {
  mock(['student.view', 'cms.manage'], {
    'GET /admin/placement/results/9': () => json(200, { ...detail, examCode: 'ABCD2345', manualSkills: { SPEAKING: { band: 5.5, comment: 'Phát âm rõ' } } }),
  })
  renderAt('/quan-tri/dau-vao/ket-qua/9')
  expect(await screen.findByText('ABCD2345')).toBeInTheDocument()
  expect(await screen.findByRole('link', { name: 'Ca tối' })).toHaveAttribute('href', '/quan-tri/dau-vao/ca-thi/3')
  expect(screen.getByText('Phát âm rõ')).toBeInTheDocument()
  expect(screen.getByText('Band 5.5')).toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Gỡ chỗ' })).not.toBeInTheDocument()
  expect(screen.queryByRole('table', { name: 'Tiến độ từng phần' })).not.toBeInTheDocument()
})

test('kết quả đang làm: hiện tiến độ từng phần; không cms.manage thì ca chỉ là chữ', async () => {
  mock(['placement.grade'], {
    'GET /admin/placement/results/9': () =>
      json(200, { ...detail, status: 'IN_PROGRESS', steps: [{ skill: 'SPEAKING', status: 'DONE' }, { skill: 'LISTENING', status: 'CURRENT' }, { skill: 'READING', status: 'TODO' }] }),
  })
  renderAt('/quan-tri/dau-vao/ket-qua/9')
  const table = within(await screen.findByRole('table', { name: 'Tiến độ từng phần' }))
  expect(table.getByRole('row', { name: /Nói/ })).toHaveTextContent('Xong')
  expect(table.getByRole('row', { name: /Nghe/ })).toHaveTextContent('Đang làm')
  expect(table.getByRole('row', { name: /Đọc/ })).toHaveTextContent('Chưa làm')
  expect(screen.getByText('Ca tối')).toBeInTheDocument()
  expect(screen.queryByRole('link', { name: 'Ca tối' })).not.toBeInTheDocument()
  expect(screen.queryByText('Mã dự thi')).not.toBeInTheDocument()
})

const resultRow = { ...detail, phoneMasked: '090***4567', phone: undefined }

test('danh sách kết quả: tên ca dưới đề, lọc theo ca và trạng thái', async () => {
  const u = userEvent.setup()
  const rows = [resultRow, { ...resultRow, id: 7, fullName: 'Vũ Chi', session: null }]
  const api = mock(['student.view'], {
    'GET /admin/placement/results': () => page(rows),
    'GET /admin/placement/results/tests': () => json(200, []),
    'GET /admin/placement/results/sessions': () => json(200, [{ id: 3, name: 'Ca tối', testTitle: 'IELTS 1' }]),
  })
  renderAt('/quan-tri/dau-vao/ket-qua')
  const table = within(await screen.findByRole('table', { name: 'Kết quả đầu vào' }))
  expect(table.getByText('Ca tối')).toBeInTheDocument()
  expect(screen.queryByRole('combobox', { name: 'Link' })).not.toBeInTheDocument()
  await screen.findByRole('option', { name: 'Ca tối · IELTS 1' })
  const status = screen.getByRole('combobox', { name: 'Trạng thái' })
  expect([...status.querySelectorAll('option')].map((o) => o.value)).toEqual(['', 'IN_PROGRESS', 'GRADING', 'DONE'])
  await u.selectOptions(screen.getByRole('combobox', { name: 'Ca' }), '3')
  await waitFor(() => expect(api.calls.filter((c) => c.path === '/admin/placement/results').at(-1)!.search.get('sessionId')).toBe('3'))
})

// Phần Nói (D-263).
const speaking = {
  questions: [{ id: 21, prompt: 'Talk about your town', payload: { part: 2, prompt: 'Talk about your town', cueCard: ['where it is'] }, media: [] }],
  holder: null as { id: number; name: string } | null, mine: false, canGrade: false, canRelease: false, band: null as number | null, comment: null as string | null, gradedAt: null,
  roomUrl: 'https://meet.example.com/ca' as string | null, inRoom: true,
}
const heldSpeaking = { ...speaking, holder: { id: 1, name: 'Cô Hà' }, mine: true, canGrade: true, canRelease: true }

// Máy chủ giả: trạng thái phần Nói đổi theo lệnh ghi.
function speakingServer(initial: typeof speaking, extra: Record<string, Handler> = {}) {
  const state = { sp: initial, writing: held as Omit<typeof paper, 'writing'> & { writing: typeof paper.writing | null }, reads: 0 }
  const set = (p: Partial<typeof speaking>) => ((state.sp = { ...state.sp, ...p }), json(200, {}))
  const api = mock(['placement.grade'], {
    'GET /admin/placement/grading/9': () => (state.reads++, json(200, { ...state.writing, speaking: state.sp })),
    'POST /admin/placement/grading/9/speaking/claim': () => set(heldSpeaking),
    'PUT /admin/placement/grading/9/speaking': (c) => set({ band: c.body!.band as number, comment: c.body!.comment as string, inRoom: false }),
    'PUT /admin/placement/grading/9/writing': (c) => ((state.writing = { ...held, band: c.body!.band as number }), json(200, {})),
    'PATCH /admin/placement/sessions/3/room': (c) => set({ roomUrl: c.body!.roomUrl as string | null }),
    ...extra,
  })
  return { ...api, state }
}
const noi = () => within(screen.getByRole('region', { name: 'Phần Nói' }))
const viet = () => within(screen.getByRole('region', { name: 'Phần Viết' }))

test('danh sách chấm: mỗi kỹ năng một dòng, nhãn Đang chờ thi Nói, lọc kỹ năng', async () => {
  const u = userEvent.setup()
  const api = mock(['placement.grade'], {
    'GET /admin/placement/grading': () => page([{ ...paper, skill: 'SPEAKING', inRoom: true, submittedAt: null }, { ...paper, skill: 'WRITING', inRoom: false }]),
    'GET /admin/placement/sessions': () => page([]),
  })
  renderAt('/quan-tri/dau-vao/cham')
  const table = within(await screen.findByRole('table', { name: 'Bài chờ chấm' }))
  expect(table.getAllByRole('link', { name: /Nguyễn An/ }).map((a) => a.getAttribute('href'))).toEqual(['/quan-tri/dau-vao/cham/9#noi', '/quan-tri/dau-vao/cham/9'])
  expect(table.getAllByText('Đang chờ thi Nói')).toHaveLength(1)
  const status = screen.getByRole('combobox', { name: 'Trạng thái' })
  expect([...status.querySelectorAll('option')].map((o) => o.value)).toEqual(['', 'WAITING', 'CLAIMED', 'GRADED'])
  await u.selectOptions(screen.getByRole('combobox', { name: 'Kỹ năng' }), 'SPEAKING')
  await waitFor(() => expect(api.calls.filter((c) => c.path === '/admin/placement/grading').at(-1)!.search.get('skill')).toBe('SPEAKING'))
})

test('khách đang chờ, chưa nộp Viết: không có khối Viết; nhận, vào phòng, lưu band; Viết tới sau tự hiện', async () => {
  vi.useFakeTimers({ shouldAdvanceTime: true })
  const u = userEvent.setup({ advanceTimers: vi.advanceTimersByTime })
  const scroll = vi.fn()
  Element.prototype.scrollIntoView = scroll
  const api = speakingServer(speaking)
  api.state.writing = { ...paper, writing: null }
  renderAt('/quan-tri/dau-vao/cham/9#noi')
  expect(await screen.findByRole('heading', { name: 'Part 2' })).toBeInTheDocument()
  expect(screen.queryByRole('region', { name: 'Phần Viết' })).not.toBeInTheDocument()
  expect(noi().getByText('Đang chờ thi Nói')).toBeInTheDocument()
  expect(noi().getByText('where it is')).toBeInTheDocument()
  expect(noi().getByRole('link', { name: speaking.roomUrl! })).toHaveAttribute('target', '_blank')
  expect(noi().queryByRole('button', { name: /Mời|Vắng|Duyệt/ })).not.toBeInTheDocument()
  expect(scroll).toHaveBeenCalled()
  await u.click(noi().getByRole('button', { name: 'Nhận chấm' }))
  await u.selectOptions(await noi().findByRole('combobox', { name: 'Band' }), '7')
  await u.click(noi().getByRole('button', { name: 'Lưu điểm' }))
  expect(await noi().findByText('Đã lưu.')).toBeInTheDocument()
  expect(api.writes().at(-1)).toMatchObject({ method: 'PUT', path: '/admin/placement/grading/9/speaking', body: { band: 7, comment: '' } })
  expect(noi().queryByText('Đang chờ thi Nói')).not.toBeInTheDocument()
  api.state.writing = held
  await vi.advanceTimersByTimeAsync(10_500)
  expect(await screen.findByRole('region', { name: 'Bài viết 1' })).toBeInTheDocument()
  delete (Element.prototype as { scrollIntoView?: unknown }).scrollIntoView
})

test('link phòng của ca: chặn không https, lỗi máy chủ đúng ô, lưu, xóa; link lạ chỉ là chữ', async () => {
  const u = userEvent.setup()
  let fail = true
  const api = speakingServer({ ...speaking, roomUrl: 'javascript:alert(1)' }, {
    'PATCH /admin/placement/sessions/3/room': (c) => {
      if (fail) return apiError(400, 'x', { roomUrl: 'Link phòng không hợp lệ' })
      api.state.sp = { ...api.state.sp, roomUrl: c.body!.roomUrl as string | null }
      return json(200, {})
    },
  })
  renderAt('/quan-tri/dau-vao/cham/9')
  const room = await screen.findByRole('textbox', { name: 'Link phòng của ca' })
  expect(noi().queryByRole('link', { name: /javascript/ })).not.toBeInTheDocument()
  await u.clear(room)
  await u.type(room, 'http://meet.example.com/a')
  await u.click(noi().getByRole('button', { name: 'Lưu link' }))
  expect(noi().getByText('Link phải bắt đầu bằng https://')).toBeInTheDocument()
  expect(api.writes()).toHaveLength(0)
  await u.clear(room)
  await u.type(room, 'https://meet.example.com/moi')
  await u.click(noi().getByRole('button', { name: 'Lưu link' }))
  expect(await noi().findByText('Link phòng không hợp lệ')).toBeInTheDocument()
  expect(room).toHaveValue('https://meet.example.com/moi')
  fail = false
  await u.click(noi().getByRole('button', { name: 'Lưu link' }))
  expect(await noi().findByText('Đã lưu cho ca.')).toBeInTheDocument()
  expect(await noi().findByRole('link', { name: 'https://meet.example.com/moi' })).toBeInTheDocument()
  await u.clear(room)
  await u.click(noi().getByRole('button', { name: 'Lưu link' }))
  expect(await noi().findByText('Chưa có link phòng.')).toBeInTheDocument()
  expect(api.writes().at(-1)!.body).toEqual({ roomUrl: null })
})

test('lưu từng phần không xóa chữ phần kia; tự làm mới giữ ô link; rời trang thì hỏi', async () => {
  vi.useFakeTimers({ shouldAdvanceTime: true })
  const u = userEvent.setup({ advanceTimers: vi.advanceTimersByTime })
  const api = speakingServer(heldSpeaking)
  const router = renderAt('/quan-tri/dau-vao/cham/9')
  const room = await screen.findByRole('textbox', { name: 'Link phòng của ca' })
  await u.type(viet().getByRole('textbox', { name: 'Nhận xét' }), 'chữ Viết')
  await u.type(noi().getByRole('textbox', { name: 'Nhận xét' }), 'chữ Nói')
  await u.clear(room)
  await u.type(room, 'https://dang-go.example.com')
  const before = api.state.reads
  await vi.advanceTimersByTimeAsync(10_500)
  expect(api.state.reads).toBeGreaterThan(before)
  expect(noi().getByRole('textbox', { name: 'Link phòng của ca' })).toHaveValue('https://dang-go.example.com')

  await u.selectOptions(noi().getByRole('combobox', { name: 'Band' }), '7')
  await u.click(noi().getByRole('button', { name: 'Lưu điểm' }))
  expect(await noi().findByText('Đã lưu.')).toBeInTheDocument()
  expect(viet().getByRole('textbox', { name: 'Nhận xét' })).toHaveValue('chữ Viết')

  const confirm = vi.spyOn(window, 'confirm').mockReturnValue(false)
  await router.navigate('/quan-tri/dau-vao/cham')
  expect(confirm).toHaveBeenCalledWith('Rời trang? Điểm Viết chưa lưu sẽ mất.')
  expect(router.state.location.pathname).toBe('/quan-tri/dau-vao/cham/9')
})

test('người khác giữ Nói thì chỉ đọc, Viết vẫn chấm được', async () => {
  speakingServer({ ...speaking, holder: { id: 7, name: 'Thầy Nam' } })
  renderAt('/quan-tri/dau-vao/cham/9')
  expect(await screen.findByText(/Thầy Nam đang giữ bài này/)).toBeInTheDocument()
  expect(noi().queryByRole('combobox')).not.toBeInTheDocument()
  expect(noi().queryByRole('button', { name: 'Nhận chấm' })).not.toBeInTheDocument()
  expect(viet().getByRole('button', { name: 'Lưu điểm' })).toBeEnabled()
})
