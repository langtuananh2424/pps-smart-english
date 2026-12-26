import { fireEvent, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../../lib/api'
import { apiError, auth, json, renderAt } from '../../../testUtils'
import { staffGroups, staffHomePath } from '../menu'
import { fromVn, vnClock, vnDate } from './vnTime'

// FR-ADM-06 (D-262) đợt 2: link, ca thi, chấm Viết, kết quả.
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

const link = { id: 5, testId: 1, testTitle: 'IELTS 1', maxUses: 1, usedCount: 0, expiresAt: '2099-01-01T00:00:00Z', revokedAt: null, note: 'Zalo', createdAt: '2026-12-25T01:00:00Z' }
const banks = [
  { id: 1, title: 'IELTS 1', status: 'PUBLISHED' },
  { id: 2, title: 'Nháp', status: 'DRAFT' },
]
const session = { id: 3, startsAt: '2099-01-02T01:00:00Z', entryUntil: '2099-01-02T01:30:00Z', capacity: 10, booked: 4, status: 'OPEN' }

test('quyền và menu: giáo viên chỉ chấm, không vào link, ca thi; vẫn về /giang-day', async () => {
  const ops = (p: string[]) => staffGroups(new Set(p)).find((g) => g.id === 'ops')?.items.map((i) => i.label)
  expect(ops(['cms.manage'])).toEqual(['Link đầu vào', 'Ca thi Nói'])
  expect(ops(['placement.grade'])).toEqual(['Chấm đầu vào', 'Kết quả đầu vào'])
  expect(staffHomePath(new Set(['class.teach', 'placement.grade']))).toBe('/giang-day')

  const api = mock(['class.teach', 'placement.grade'], {})
  renderAt('/quan-tri/dau-vao/link')
  expect(await screen.findByRole('heading', { name: 'Không có quyền truy cập' })).toBeInTheDocument()
  expect(api.calls).toHaveLength(0)
})

test('người chỉ có cms.manage không vào được màn chấm', async () => {
  const api = mock(['cms.manage'], {})
  renderAt('/quan-tri/dau-vao/cham/9')
  expect(await screen.findByRole('heading', { name: 'Không có quyền truy cập' })).toBeInTheDocument()
  expect(api.calls).toHaveLength(0)
})

test('tạo link: mặc định 1 lượt 30 ngày, lỗi máy chủ tại ô, không mất dữ liệu, link hiện một lần', async () => {
  const u = userEvent.setup()
  let fail = true
  const api = mock(['cms.manage'], {
    'GET /admin/placement/links': () => page([]),
    'GET /admin/cms/placement/banks': () => json(200, banks),
    'POST /admin/placement/links': () => (fail ? apiError(400, 'Dữ liệu không hợp lệ', { testId: 'Đề không còn xuất bản' }) : json(201, { id: 5, url: 'https://x/kiem-tra-dau-vao?link=abc' })),
  })
  renderAt('/quan-tri/dau-vao/link')
  await u.click(await screen.findByRole('button', { name: 'Tạo link' }))
  const dialog = within(screen.getByRole('dialog'))
  expect(await dialog.findByLabelText('Số lượt')).toHaveValue('1')
  expect(dialog.getByText('0 là không giới hạn.')).toBeInTheDocument()
  expect(dialog.queryByRole('option', { name: 'Nháp' })).not.toBeInTheDocument()
  await u.selectOptions(dialog.getByRole('combobox'), '1')
  await u.type(dialog.getByLabelText('Ghi chú'), 'Lớp A')
  await u.click(dialog.getByRole('button', { name: 'Tạo link' }))
  expect(await dialog.findByText('Đề không còn xuất bản')).toBeInTheDocument()
  expect(dialog.getByLabelText('Ghi chú')).toHaveValue('Lớp A')
  fail = false
  await u.click(dialog.getByRole('button', { name: 'Tạo link' }))
  expect(await screen.findByDisplayValue('https://x/kiem-tra-dau-vao?link=abc')).toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'Chép link' })).toBeInTheDocument()
  const body = api.writes()[1].body!
  expect(body).toMatchObject({ testId: 1, maxUses: 1, note: 'Lớp A' })
  const days = (Date.parse(body.expiresAt as string) - Date.now()) / 86_400_000
  expect(days).toBeGreaterThan(29.9)
  expect(days).toBeLessThan(30.01)
})

test('chi tiết link: người đã dùng, thu hồi có hỏi lại', async () => {
  const u = userEvent.setup()
  let revoked = false
  const api = mock(['cms.manage', 'student.view'], {
    'GET /admin/placement/links/5': () => json(200, { ...link, revokedAt: revoked ? '2026-12-25T02:00:00Z' : null }),
    'GET /admin/placement/links/5/attempts': () => page([{ id: 9, fullName: 'Nguyễn An', phoneMasked: '090***4567', startedAt: '2026-12-25T01:00:00Z', status: 'GRADING' }]),
    'POST /admin/placement/links/5/revoke': () => {
      revoked = true
      return json(200, {})
    },
  })
  renderAt('/quan-tri/dau-vao/link/5')
  expect(await screen.findByRole('link', { name: 'Nguyễn An' })).toHaveAttribute('href', '/quan-tri/dau-vao/ket-qua/9')
  expect(screen.getByText('Chờ chấm')).toBeInTheDocument()
  await u.click(screen.getByRole('button', { name: 'Thu hồi' }))
  expect(api.writes()).toHaveLength(0)
  await u.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Thu hồi' }))
  expect(await screen.findByText('Đã thu hồi')).toBeInTheDocument()
})

test('ca thi: tạo theo giờ Việt Nam, mặc định 10 chỗ, lỗi số chỗ đúng ô', async () => {
  const u = userEvent.setup()
  let fail = true
  const api = mock(['cms.manage'], {
    'GET /admin/placement/sessions': () => page([]),
    'POST /admin/placement/sessions': () => (fail ? json(409, { error: { code: 'placement_session_capacity', message: 'Số chỗ thấp hơn số đã chọn' } }) : json(201, {})),
  })
  renderAt('/quan-tri/dau-vao/ca-thi')
  await u.click(await screen.findByRole('button', { name: 'Tạo ca' }))
  const dialog = within(screen.getByRole('dialog'))
  expect(dialog.getByLabelText('Số chỗ')).toHaveValue('10')
  fireEvent.change(dialog.getByLabelText('Ngày'), { target: { value: '2099-03-04' } })
  fireEvent.change(dialog.getByLabelText('Giờ mở'), { target: { value: '08:00' } })
  fireEvent.change(dialog.getByLabelText('Hạn chọn ca'), { target: { value: '07:00' } })
  await u.click(dialog.getByRole('button', { name: 'Tạo ca' }))
  expect(dialog.getByText('Hạn chọn ca phải sau giờ mở')).toBeInTheDocument()
  expect(api.writes()).toHaveLength(0)
  fireEvent.change(dialog.getByLabelText('Hạn chọn ca'), { target: { value: '08:30' } })
  await u.click(dialog.getByRole('button', { name: 'Tạo ca' }))
  expect(await dialog.findByText('Số chỗ thấp hơn số đã chọn')).toBeInTheDocument()
  expect(dialog.getByLabelText('Ngày')).toHaveValue('2099-03-04')
  fail = false
  await u.click(dialog.getByRole('button', { name: 'Tạo ca' }))
  await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
  expect(api.writes()[1].body).toEqual({ startsAt: '2099-03-04T01:00:00.000Z', entryUntil: '2099-03-04T01:30:00.000Z', capacity: 10, roomUrl: null })
})

test('giờ Việt Nam: qua nửa đêm UTC vẫn đúng ngày', () => {
  expect([vnDate('2026-12-25T20:00:00Z'), vnClock('2026-12-25T20:00:00Z')]).toEqual(['2026-12-26', '03:00'])
  expect(fromVn('2026-12-26', '03:00').toISOString()).toBe('2026-12-25T20:00:00.000Z')
})

test('ca thi: sửa không hạ dưới số đã chọn; hủy có hỏi lại và nhắc liên hệ; tab Đã qua', async () => {
  const u = userEvent.setup()
  const api = mock(['cms.manage', 'student.view'], {
    'GET /admin/placement/sessions': (c) => page(c.search.get('scope') === 'PAST' ? [] : [session]),
    'POST /admin/placement/sessions/3/cancel': () => json(200, {}),
  })
  renderAt('/quan-tri/dau-vao/ca-thi')
  const table = within(await screen.findByRole('table', { name: 'Ca thi Nói' }))
  expect(table.getByText('02/01/2099')).toBeInTheDocument()
  expect(table.getByText('08:00')).toBeInTheDocument()
  expect(table.getByText('4/10')).toBeInTheDocument()
  expect(table.getByRole('columnheader', { name: 'Hạn chọn ca' })).toBeInTheDocument()
  await u.click(table.getByRole('button', { name: /Thao tác ca/ }))
  expect(screen.getByRole('menuitem', { name: 'Người thi' })).toHaveAttribute('href', '/quan-tri/dau-vao/ket-qua?sessionId=3')
  await u.click(screen.getByRole('menuitem', { name: 'Sửa' }))
  const edit = within(screen.getByRole('dialog'))
  await u.clear(edit.getByLabelText('Số chỗ'))
  await u.type(edit.getByLabelText('Số chỗ'), '3')
  await u.click(edit.getByRole('button', { name: 'Lưu' }))
  expect(edit.getByText('Đã có 4 người chọn')).toBeInTheDocument()
  vi.spyOn(window, 'confirm').mockReturnValue(true)
  await u.click(edit.getByRole('button', { name: 'Hủy' }))

  await u.click(table.getByRole('button', { name: /Thao tác ca/ }))
  await u.click(screen.getByRole('menuitem', { name: 'Hủy ca' }))
  const confirm = within(screen.getByRole('dialog'))
  expect(confirm.getByText(/4 người đã chọn phải chọn ca khác. Hãy gọi báo/)).toBeInTheDocument()
  expect(api.writes()).toHaveLength(0)
  await u.click(confirm.getByRole('button', { name: 'Hủy ca' }))
  await waitFor(() => expect(api.writes().map((c) => c.path)).toEqual(['/admin/placement/sessions/3/cancel']))
  await u.click(screen.getByRole('button', { name: 'Đã qua' }))
  expect(await screen.findByText('Chưa có ca đã qua.')).toBeInTheDocument()
})

const paper = {
  attemptId: 9, fullName: 'Nguyễn An', phoneMasked: '090***4567', phone: '0901234567', testTitle: 'IELTS 1', sessionId: 3,
  sessionStartsAt: '2026-12-25T01:00:00Z', submittedAt: '2026-12-25T02:00:00Z', holder: null as { id: number; name: string } | null,
  mine: false, band: null as number | null, gradedAt: null, comment: null as string | null, canGrade: true, canRelease: false,
  skills: { READING: { correct: 3, total: 4, percent: 75, band: 5, level: null } },
  writing: { questions: [{ id: 1, prompt: 'Describe the chart', promptHtml: null, payload: null, media: [], text: 'Line one\n<img src=x onerror=alert(1)>', wordCount: 3 }] },
}
const held = { ...paper, holder: { id: 1, name: 'Cô Hà' }, mine: true, canRelease: true }

test('danh sách chờ chấm: lọc trạng thái, ca; hiện người giữ', async () => {
  const u = userEvent.setup()
  const api = mock(['placement.grade'], {
    'GET /admin/placement/grading': () => page([{ ...paper, holder: { id: 7, name: 'Thầy Nam' } }]),
    'GET /admin/placement/sessions': (c) => page(c.search.get('scope') === 'PAST' ? [] : [session]),
  })
  renderAt('/quan-tri/dau-vao/cham')
  const table = within(await screen.findByRole('table', { name: 'Bài chờ chấm' }))
  expect(table.getByText('Thầy Nam')).toBeInTheDocument()
  expect(table.getByText('Đang chấm')).toBeInTheDocument()
  expect(table.getByRole('link', { name: /Nguyễn An/ })).toHaveAttribute('href', '/quan-tri/dau-vao/cham/9')
  await screen.findByRole('option', { name: '02/01/2099 08:00–08:30' })
  await u.selectOptions(screen.getByRole('combobox', { name: 'Ca thi Nói' }), '3')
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

const detail = {
  id: 9, fullName: 'Nguyễn An', phone: '0901234567', testId: 1, testTitle: 'IELTS 1', kind: 'IELTS', guest: true, status: 'BOOKED',
  startedAt: '2026-12-25T01:00:00Z', submittedAt: '2026-12-25T01:30:00Z', overallBand: null, overallLevel: null, skills: {},
  session, pendingSkills: ['WRITING'], manualSkills: { WRITING: { band: null, comment: null } },
}

test('kết quả: ca, mã dự thi, gỡ chỗ khi có cms.manage', async () => {
  const u = userEvent.setup()
  const api = mock(['student.view', 'cms.manage'], {
    'GET /admin/placement/results/9': () => json(200, { ...detail, examCode: 'ABCD2345' }),
    'DELETE /admin/placement/sessions/3/attempts/9': () => new Response(null, { status: 204 }),
  })
  renderAt('/quan-tri/dau-vao/ket-qua/9')
  expect(await screen.findByText('ABCD2345')).toBeInTheDocument()
  expect(screen.getByText('02/01/2099 08:00–08:30')).toBeInTheDocument()
  await u.click(screen.getByRole('button', { name: 'Gỡ chỗ' }))
  await u.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Gỡ chỗ' }))
  await waitFor(() => expect(api.writes().map((c) => c.method)).toEqual(['DELETE']))
})

test('kết quả: không cms.manage thì không gỡ; band và nhận xét Viết; không có mã', async () => {
  mock(['placement.grade'], {
    'GET /admin/placement/results/9': () => json(200, { ...detail, status: 'DONE', manualSkills: { WRITING: { band: 6, comment: 'Ý rõ' } }, pendingSkills: [] }),
  })
  renderAt('/quan-tri/dau-vao/ket-qua/9')
  expect(await screen.findByText('Ý rõ')).toBeInTheDocument()
  expect(screen.getByText('Band 6.0')).toBeInTheDocument()
  expect(screen.queryByText('Mã dự thi')).not.toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Gỡ chỗ' })).not.toBeInTheDocument()
})

const resultRow = { ...detail, phoneMasked: '090***4567', phone: undefined }
const linkOptions = [{ id: 5, note: 'Phụ huynh Zalo', testTitle: 'IELTS 1' }, { id: 6, note: null, testTitle: 'IELTS 1' }]

test('danh sách kết quả: tên link dưới đề, trống thì Link #id, lượt không link không hiện gì, lọc linkId', async () => {
  const u = userEvent.setup()
  const rows = [
    { ...resultRow, id: 9, link: { id: 5, note: 'Phụ huynh Zalo' } },
    { ...resultRow, id: 8, fullName: 'Lê Bình', link: { id: 6, note: null } },
    { ...resultRow, id: 7, fullName: 'Vũ Chi', link: null },
  ]
  const api = mock(['student.view'], {
    'GET /admin/placement/results': () => page(rows),
    'GET /admin/placement/results/tests': () => json(200, []),
    'GET /admin/placement/results/links': () => json(200, linkOptions),
    'GET /admin/placement/sessions': () => page([]),
  })
  renderAt('/quan-tri/dau-vao/ket-qua')
  const table = within(await screen.findByRole('table', { name: 'Kết quả đầu vào' }))
  expect(table.getByText('Phụ huynh Zalo')).toBeInTheDocument()
  expect(table.getByText('Link #6')).toBeInTheDocument()
  expect(table.getByRole('row', { name: /Vũ Chi/ })).not.toHaveTextContent('Link')
  await screen.findByRole('option', { name: 'Link #6 · IELTS 1' })
  await u.selectOptions(screen.getByRole('combobox', { name: 'Link' }), '6')
  await waitFor(() => expect(api.calls.filter((c) => c.path === '/admin/placement/results').at(-1)!.search.get('linkId')).toBe('6'))
})

test.each([
  ['có cms.manage thì bấm sang link', ['student.view', 'cms.manage'], true],
  ['không cms.manage chỉ thấy chữ', ['student.view'], false],
])('chi tiết kết quả %s', async (_, perms, clickable) => {
  mock(perms, { 'GET /admin/placement/results/9': () => json(200, { ...detail, link: { id: 6, note: '' } }) })
  renderAt('/quan-tri/dau-vao/ket-qua/9')
  expect(await screen.findByText('Link #6')).toBeInTheDocument()
  const a = screen.queryByRole('link', { name: 'Link #6' })
  if (clickable) expect(a).toHaveAttribute('href', '/quan-tri/dau-vao/link/6')
  else expect(a).not.toBeInTheDocument()
})

test('chi tiết lượt không link không có ô Link', async () => {
  mock(['student.view'], { 'GET /admin/placement/results/9': () => json(200, { ...detail, link: null }) })
  renderAt('/quan-tri/dau-vao/ket-qua/9')
  await screen.findByRole('heading', { name: 'Nguyễn An' })
  expect(screen.queryByText('Link', { selector: 'dt' })).not.toBeInTheDocument()
})

// Đợt 3: thi Nói.
const speaking = {
  questions: [{ id: 21, prompt: 'Talk about your town', payload: { part: 2, prompt: 'Talk about your town', cueCard: ['where it is'] }, media: [] }],
  holder: null as { id: number; name: string } | null, mine: false, canRelease: false, band: null as number | null, comment: null as string | null, gradedAt: null,
  requestedAt: null as string | null, invitedAt: null as string | null, roomUrl: null as string | null, sessionId: 4, sessionRoomUrl: 'https://meet.example.com/ca' as string | null, absentAt: null as string | null, retake: false, available: true,
}
const heldSpeaking = { ...speaking, holder: { id: 1, name: 'Cô Hà' }, mine: true, canRelease: true }

// Máy chủ giả: trạng thái phần Nói đổi theo lệnh ghi.
function speakingServer(initial: typeof speaking, extra: Record<string, Handler> = {}) {
  const state = { sp: initial, writing: held as typeof paper, reads: 0 }
  const set = (p: Partial<typeof speaking>) => ((state.sp = { ...state.sp, ...p }), json(200, {}))
  const api = mock(['placement.grade'], {
    'GET /admin/placement/grading/9': () => (state.reads++, json(200, { ...state.writing, speaking: state.sp })),
    'POST /admin/placement/grading/9/speaking/claim': () => set(heldSpeaking),
    'POST /admin/placement/grading/9/speaking/invite': (c) => set({ invitedAt: '2026-12-25T03:00:00Z', roomUrl: c.body!.roomUrl as string | null }),
    'POST /admin/placement/grading/9/speaking/absent': () => set({ holder: null, mine: false, canRelease: false, absentAt: '2026-12-25T03:00:00Z', available: false }),
    'PUT /admin/placement/grading/9/speaking': (c) => set({ band: c.body!.band as number, comment: c.body!.comment as string }),
    'PUT /admin/placement/grading/9/writing': (c) => ((state.writing = { ...held, band: c.body!.band as number }), json(200, {})),
    'PATCH /admin/placement/sessions/4/room': () => json(200, {}),
    ...extra,
  })
  return { ...api, state }
}
const noi = () => within(screen.getByRole('region', { name: 'Phần Nói' }))
const viet = () => within(screen.getByRole('region', { name: 'Phần Viết' }))

test('danh sách chấm: mỗi kỹ năng một dòng, lọc kỹ năng và Vắng, dòng Nói mở tới khối Nói', async () => {
  const u = userEvent.setup()
  const api = mock(['placement.grade'], {
    'GET /admin/placement/grading': () => page([{ ...paper, skill: 'WRITING' }, { ...paper, skill: 'SPEAKING' }]),
    'GET /admin/placement/sessions': () => page([]),
  })
  renderAt('/quan-tri/dau-vao/cham')
  const table = within(await screen.findByRole('table', { name: 'Bài chờ chấm' }))
  expect(table.getAllByRole('link', { name: /Nguyễn An/ }).map((a) => a.getAttribute('href'))).toEqual(['/quan-tri/dau-vao/cham/9', '/quan-tri/dau-vao/cham/9#noi'])
  await u.selectOptions(screen.getByRole('combobox', { name: 'Kỹ năng' }), 'SPEAKING')
  await u.selectOptions(screen.getByRole('combobox', { name: 'Trạng thái' }), 'ABSENT')
  await waitFor(() => {
    const q = api.calls.filter((c) => c.path === '/admin/placement/grading').at(-1)!.search
    expect([q.get('skill'), q.get('status')]).toEqual(['SPEAKING', 'ABSENT'])
  })
  expect(within(await screen.findByRole('table', { name: 'Bài chờ chấm' })).getAllByText('Vắng')).toHaveLength(2)
})

test('mở từ dòng Nói thì cuộn tới khối Nói; đề theo Part; lượt không Nói không có khối', async () => {
  const scroll = vi.fn()
  Element.prototype.scrollIntoView = scroll
  speakingServer(speaking)
  renderAt('/quan-tri/dau-vao/cham/9#noi')
  expect(await screen.findByRole('heading', { name: 'Part 2' })).toBeInTheDocument()
  expect(noi().getAllByText('Talk about your town')).toHaveLength(1)
  expect(noi().getByText('where it is')).toBeInTheDocument()
  expect(noi().getByText(/bật phòng chờ/)).toBeInTheDocument()
  expect(noi().queryByRole('textbox')).not.toBeInTheDocument()
  expect(scroll).toHaveBeenCalled()
  delete (Element.prototype as { scrollIntoView?: unknown }).scrollIntoView
})

test('nhận Nói, link điền theo ca, chặn link không https, mời, mời lại với link trống', async () => {
  const u = userEvent.setup()
  const api = speakingServer(speaking)
  renderAt('/quan-tri/dau-vao/cham/9')
  await u.click(await within(await screen.findByRole('region', { name: 'Phần Nói' })).findByRole('button', { name: 'Nhận chấm' }))
  const room = await noi().findByRole('textbox', { name: 'Link phòng Nói' })
  expect(room).toHaveValue('https://meet.example.com/ca')
  await u.clear(room)
  await u.type(room, 'http://meet.example.com/a')
  await u.click(noi().getByRole('button', { name: 'Mời vào thi' }))
  expect(noi().getByText('Link phải bắt đầu bằng https://')).toBeInTheDocument()
  expect(api.writes()).toHaveLength(1)
  await u.clear(room)
  await u.type(room, 'https://zoom.example.com/rieng')
  await u.click(noi().getByRole('button', { name: 'Mời vào thi' }))
  expect(await noi().findByRole('link', { name: 'https://zoom.example.com/rieng' })).toHaveAttribute('rel', 'noopener noreferrer')
  expect(api.writes().at(-1)!.body).toEqual({ roomUrl: 'https://zoom.example.com/rieng' })
  await u.clear(noi().getByRole('textbox', { name: 'Link phòng Nói' }))
  await u.click(noi().getByRole('button', { name: 'Mời lại' }))
  expect(await noi().findByText(/Không kèm link/)).toBeInTheDocument()
  expect(api.writes().at(-1)!.body).toEqual({ roomUrl: null })
})

test('Dùng cho cả ca; link máy chủ không https chỉ hiện chữ; lỗi link đúng ô', async () => {
  const u = userEvent.setup()
  let fail = true
  const api = speakingServer({ ...heldSpeaking, sessionId: 4, sessionRoomUrl: 'javascript:alert(1)' }, {
    'PATCH /admin/placement/sessions/4/room': () => (fail ? apiError(400, 'x', { roomUrl: 'Link phòng không hợp lệ' }) : json(200, {})),
  })
  renderAt('/quan-tri/dau-vao/cham/9')
  const room = await screen.findByRole('textbox', { name: 'Link phòng Nói' })
  expect(noi().queryByRole('link', { name: /javascript/ })).not.toBeInTheDocument()
  await u.clear(room)
  await u.type(room, 'https://meet.example.com/moi')
  await u.click(noi().getByRole('button', { name: 'Dùng cho cả ca' }))
  expect(await noi().findByText('Link phòng không hợp lệ')).toBeInTheDocument()
  expect(room).toHaveValue('https://meet.example.com/moi')
  fail = false
  await u.click(noi().getByRole('button', { name: 'Dùng cho cả ca' }))
  expect(await noi().findByText('Đã lưu cho ca.')).toBeInTheDocument()
  expect(api.writes().at(-1)!.body).toEqual({ roomUrl: 'https://meet.example.com/moi' })
})

test('lưu từng phần không xóa chữ phần kia; tự làm mới giữ ô link; chấm khi chưa mời', async () => {
  vi.useFakeTimers({ shouldAdvanceTime: true })
  const u = userEvent.setup({ advanceTimers: vi.advanceTimersByTime })
  const api = speakingServer(heldSpeaking)
  const router = renderAt('/quan-tri/dau-vao/cham/9')
  await screen.findByRole('textbox', { name: 'Link phòng Nói' })
  await u.type(viet().getByRole('textbox', { name: 'Nhận xét' }), 'chữ Viết')
  await u.type(noi().getByRole('textbox', { name: 'Nhận xét' }), 'chữ Nói')
  await u.clear(noi().getByRole('textbox', { name: 'Link phòng Nói' }))
  await u.type(noi().getByRole('textbox', { name: 'Link phòng Nói' }), 'https://dang-go.example.com')
  const before = api.state.reads
  await vi.advanceTimersByTimeAsync(10_500)
  expect(api.state.reads).toBeGreaterThan(before)
  expect(noi().getByRole('textbox', { name: 'Link phòng Nói' })).toHaveValue('https://dang-go.example.com')

  await u.selectOptions(noi().getByRole('combobox', { name: 'Band' }), '7')
  await u.click(noi().getByRole('button', { name: 'Lưu điểm' }))
  expect(await noi().findByText('Đã lưu.')).toBeInTheDocument()
  expect(api.writes().at(-1)).toMatchObject({ method: 'PUT', path: '/admin/placement/grading/9/speaking', body: { band: 7, comment: 'chữ Nói' } })
  expect(viet().getByRole('textbox', { name: 'Nhận xét' })).toHaveValue('chữ Viết')

  const confirm = vi.spyOn(window, 'confirm').mockReturnValue(false)
  await router.navigate('/quan-tri/dau-vao/cham')
  expect(confirm).toHaveBeenCalledWith('Rời trang? Điểm Viết chưa lưu sẽ mất.')
  expect(router.state.location.pathname).toBe('/quan-tri/dau-vao/cham/9')
})

test('vắng phải hỏi lại, xong tự nhả và giữ phần Viết; nhận lại được khi khách tới muộn', async () => {
  const u = userEvent.setup()
  const api = speakingServer(heldSpeaking)
  renderAt('/quan-tri/dau-vao/cham/9')
  await u.type(await within(await screen.findByRole('region', { name: 'Phần Viết' })).findByRole('textbox', { name: 'Nhận xét' }), 'giữ lại')
  await u.click(noi().getByRole('button', { name: 'Vắng' }))
  expect(api.writes()).toHaveLength(0)
  await u.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Vắng' }))
  expect(await noi().findByText(/Khách tới muộn thì bấm Nhận chấm/)).toBeInTheDocument()
  expect(noi().getByRole('button', { name: 'Nhận chấm' })).toBeInTheDocument()
  expect(noi().queryByRole('textbox')).not.toBeInTheDocument()
  expect(viet().getByRole('textbox', { name: 'Nhận xét' })).toHaveValue('giữ lại')
})

test('người khác giữ Nói thì chỉ đọc, Viết vẫn chấm được', async () => {
  speakingServer({ ...speaking, holder: { id: 7, name: 'Thầy Nam' } })
  renderAt('/quan-tri/dau-vao/cham/9')
  expect(await screen.findByText(/Thầy Nam đang giữ bài này/)).toBeInTheDocument()
  expect(noi().queryByRole('button')).not.toBeInTheDocument()
  expect(viet().getByRole('button', { name: 'Lưu điểm' })).toBeEnabled()
})

test('ca thi: ô Link phòng Nói, chặn link sai, gửi kèm khi tạo', async () => {
  const u = userEvent.setup()
  const api = mock(['cms.manage'], {
    'GET /admin/placement/sessions': () => page([]),
    'POST /admin/placement/sessions': () => json(201, {}),
  })
  renderAt('/quan-tri/dau-vao/ca-thi')
  await u.click(await screen.findByRole('button', { name: 'Tạo ca' }))
  const dialog = within(screen.getByRole('dialog'))
  fireEvent.change(dialog.getByLabelText('Ngày'), { target: { value: '2099-03-04' } })
  fireEvent.change(dialog.getByLabelText('Giờ mở'), { target: { value: '08:00' } })
  fireEvent.change(dialog.getByLabelText('Hạn chọn ca'), { target: { value: '08:30' } })
  await u.type(dialog.getByLabelText('Link phòng Nói'), 'https://u:p@meet.example.com')
  await u.click(dialog.getByRole('button', { name: 'Tạo ca' }))
  expect(dialog.getByText('Link phải bắt đầu bằng https://')).toBeInTheDocument()
  expect(api.writes()).toHaveLength(0)
  await u.clear(dialog.getByLabelText('Link phòng Nói'))
  await u.type(dialog.getByLabelText('Link phòng Nói'), 'https://meet.example.com/x')
  await u.click(dialog.getByRole('button', { name: 'Tạo ca' }))
  await waitFor(() => expect(api.writes()[0]?.body).toMatchObject({ roomUrl: 'https://meet.example.com/x' }))
})

test('kết quả: trạng thái Vắng Nói và điểm Nói', async () => {
  mock(['placement.grade'], {
    'GET /admin/placement/results/9': () => json(200, { ...detail, status: 'ABSENT', pendingSkills: ['SPEAKING'], manualSkills: { SPEAKING: { band: 5.5, comment: 'Phát âm rõ' } } }),
  })
  renderAt('/quan-tri/dau-vao/ket-qua/9')
  expect(await screen.findByText('Vắng Nói')).toBeInTheDocument()
  expect(screen.getByRole('heading', { name: 'Điểm Nói' })).toBeInTheDocument()
  expect(screen.getByText('Phát âm rõ')).toBeInTheDocument()
})

// D-263: xin thi ngay.
const requested = { ...speaking, requestedAt: '2026-12-25T03:00:00Z', available: true }

test('danh sách chấm: nhãn và bộ lọc Xin thi ngay', async () => {
  const u = userEvent.setup()
  const api = mock(['placement.grade'], {
    'GET /admin/placement/grading': () => page([{ ...paper, skill: 'SPEAKING', requestedAt: '2026-12-25T03:00:00Z' }]),
    'GET /admin/placement/sessions': () => page([]),
  })
  renderAt('/quan-tri/dau-vao/cham')
  const table = within(await screen.findByRole('table', { name: 'Bài chờ chấm' }))
  expect(table.getByText('Xin thi ngay')).toBeInTheDocument()
  await u.selectOptions(screen.getByRole('combobox', { name: 'Trạng thái' }), 'REQUESTED')
  await waitFor(() => expect(api.calls.filter((c) => c.path === '/admin/placement/grading').at(-1)!.search.get('status')).toBe('REQUESTED'))
})

test('duyệt không cần nhận chấm: gửi link, không có nút Vắng, không dùng cho cả ca khi chưa giữ', async () => {
  const u = userEvent.setup()
  const api = speakingServer(requested, {
    'POST /admin/placement/grading/9/speaking/invite': (c) => {
      api.state.sp = { ...heldSpeaking, invitedAt: '2026-12-25T03:05:00Z', roomUrl: c.body!.roomUrl as string }
      return json(200, {})
    },
  })
  renderAt('/quan-tri/dau-vao/cham/9')
  const panel = within(await screen.findByRole('region', { name: 'Phần Nói' }))
  expect(panel.getByText(/^Xin thi ngay lúc 25\/12\/2026/)).toBeInTheDocument()
  expect(panel.getByRole('button', { name: 'Hẹn ca khác' })).toBeInTheDocument()
  expect(panel.queryByRole('button', { name: 'Vắng' })).not.toBeInTheDocument()
  expect(panel.queryByRole('button', { name: 'Dùng cho cả ca' })).not.toBeInTheDocument()
  await u.click(panel.getByRole('button', { name: 'Duyệt' }))
  expect(await panel.findByRole('button', { name: 'Mời lại' })).toBeInTheDocument()
  expect(api.writes().at(-1)).toMatchObject({ path: '/admin/placement/grading/9/speaking/invite', body: { roomUrl: 'https://meet.example.com/ca' } })
})

test('hẹn ca khác: gọi decline, báo xong, hết nút duyệt', async () => {
  const u = userEvent.setup()
  const api = speakingServer(requested, {
    'POST /admin/placement/grading/9/speaking/decline': () => ((api.state.sp = { ...speaking, available: false }), json(200, {})),
  })
  renderAt('/quan-tri/dau-vao/cham/9')
  await u.click(await screen.findByRole('button', { name: 'Hẹn ca khác' }))
  expect(await noi().findByText('Đã hẹn ca khác.')).toBeInTheDocument()
  expect(noi().queryByRole('button', { name: 'Duyệt' })).not.toBeInTheDocument()
  expect(api.writes().map((c) => c.path)).toEqual(['/admin/placement/grading/9/speaking/decline'])
})

test('người khác đang giữ: thấy giờ xin, không có nút; vừa bị nhận trước thì còn báo lỗi', async () => {
  const u = userEvent.setup()
  const api = speakingServer(requested, {
    'POST /admin/placement/grading/9/speaking/invite': () => {
      api.state.sp = { ...requested, holder: { id: 7, name: 'Thầy Nam' } }
      return apiError(409, 'Bài đã có người nhận')
    },
  })
  renderAt('/quan-tri/dau-vao/cham/9')
  await u.click(await screen.findByRole('button', { name: 'Duyệt' }))
  expect(await noi().findByText(/Thầy Nam đang giữ bài này/)).toBeInTheDocument()
  expect(noi().getByText('Bài đã có người nhận')).toBeInTheDocument()
  expect(noi().getByText(/Xin thi ngay lúc/)).toBeInTheDocument()
  expect(noi().queryByRole('button')).not.toBeInTheDocument()
})

test('kết quả: trạng thái Chưa làm Viết, gỡ chỗ được khi chưa có band Nói', async () => {
  mock(['student.view', 'cms.manage'], { 'GET /admin/placement/results/9': () => json(200, { ...detail, status: 'NEED_WRITING' }) })
  renderAt('/quan-tri/dau-vao/ket-qua/9')
  expect(await screen.findByText('Chưa làm Viết')).toBeInTheDocument()
  expect(await screen.findByRole('button', { name: 'Gỡ chỗ' })).toBeInTheDocument()
})
