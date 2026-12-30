import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../../lib/api'
import { auth, json, renderAt } from '../../../testUtils'

// Tester, D-269: chọn kỹ năng của ca khi chi tiết đề tải chậm hoặc đã cũ, bàn phím, lượt thiếu kỹ năng ở trang kết quả.
const bank = (id: number) => ({ id, title: `Đề ${id}`, status: 'PUBLISHED', placementKind: 'IELTS' })
const paper = (id: number, ...skills: string[]) => json(200, { bank: bank(id), questions: skills.map((skill, i) => ({ id: i, skill })) })
const session = {
  id: 3, name: 'Ca tối', testId: 1, testTitle: 'Đề 1', url: 'https://x/kiem-tra-dau-vao?link=abc', roomUrl: null, maxUses: 10, usedCount: 0, expiresAt: '2099-01-01T00:00:00Z',
  closedAt: null, skillOrder: null, skills: null as string[] | null, listenLimit: 1, createdAt: '2026-12-25T01:00:00Z',
}
const never = () => new Promise<Response>(() => {})

function mock(handlers: Record<string, () => Response | Promise<Response>>, perms = ['cms.manage']) {
  const writes: Record<string, unknown>[] = []
  const all: typeof handlers = {
    'GET /auth/refresh': () => json(200, { ...auth, user: { ...auth.user, role: 'TEACHER' } }), 'POST /auth/refresh': () => json(200, { ...auth, user: { ...auth.user, role: 'TEACHER' } }),
    'GET /me/permissions': () => json(200, { permissions: perms }),
    'GET /admin/cms/placement/banks': () => json(200, [bank(1), bank(2)]),
    'GET /admin/placement/sessions': () => json(200, { data: [], nextCursor: null, total: 0 }),
    'GET /admin/placement/sessions/3': () => json(200, session),
    'GET /admin/placement/sessions/3/attempts': () => json(200, { data: [], nextCursor: null, total: 0 }),
    'POST /admin/placement/sessions': () => json(200, session), 'PUT /admin/placement/sessions/3': () => json(200, session),
    ...handlers,
  }
  vi.stubGlobal('fetch', async (url: string, init?: RequestInit) => {
    const key = `${init?.method ?? 'GET'} ${new URL(url, 'http://x').pathname.replace('/api', '')}`
    if (init?.body && !key.includes('/auth/')) writes.push(JSON.parse(String(init.body)))
    return all[key]?.() ?? json(404)
  })
  return writes
}

beforeEach(() => setAccessToken(null))
afterEach(() => { vi.restoreAllMocks(); vi.unstubAllGlobals() })

test('đổi đề khi chi tiết đề mới chưa về: không giữ lựa chọn của đề cũ', async () => {
  const u = userEvent.setup()
  const writes = mock({ 'GET /admin/cms/banks/1': () => paper(1, 'LISTENING', 'READING'), 'GET /admin/cms/banks/2': never })
  renderAt('/quan-tri/dau-vao/ca-thi')
  await u.click(await screen.findByRole('button', { name: 'Tạo ca' }))
  const dialog = within(screen.getByRole('dialog'))
  await dialog.findByRole('option', { name: /Đề 1/ })
  await u.type(dialog.getByLabelText('Tên ca'), 'Ca A')
  await u.selectOptions(dialog.getByRole('combobox', { name: 'Đề' }), '1')
  await u.click(await dialog.findByRole('checkbox', { name: 'Nghe' }))
  await u.selectOptions(dialog.getByRole('combobox', { name: 'Đề' }), '2')
  expect(dialog.queryByRole('checkbox')).not.toBeInTheDocument()
  await u.click(dialog.getByRole('button', { name: 'Tạo ca' }))
  await waitFor(() => expect(writes).toHaveLength(1))
  expect(writes[0]).toMatchObject({ testId: 2 })
  expect(writes[0]).not.toHaveProperty('skills')
})

test('ca đủ kỹ năng, chỉ đổi tên bằng chi tiết đề đã cũ: không biến thành ca thiếu kỹ năng', async () => {
  const u = userEvent.setup()
  let load: () => Response | Promise<Response> = () => paper(1, 'LISTENING', 'READING')
  const writes = mock({ 'GET /admin/cms/banks/1': () => load() })
  renderAt('/quan-tri/dau-vao/ca-thi/3')
  await u.click(await screen.findByRole('button', { name: 'Sửa' }))
  await within(screen.getByRole('dialog')).findByRole('checkbox', { name: 'Nghe' })
  await u.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Hủy' }))
  load = never // người khác vừa thêm câu Viết vào đề; bản mới chưa tải xong
  await u.click(screen.getByRole('button', { name: 'Sửa' }))
  await u.type(within(screen.getByRole('dialog')).getByLabelText('Tên ca'), ' 2')
  await u.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Lưu' }))
  await waitFor(() => expect(writes).toHaveLength(1))
  // gửi [Nghe, Đọc] khi đề đã có Viết thì máy chủ lưu thành ca thiếu kỹ năng, lượt sau mất band tổng
  expect((writes[0].skills as string[] | undefined) ?? ['WRITING']).toContain('WRITING')
})

test('bật tắt bằng phím cách, đổi chỗ không đổi lựa chọn; lỗi gắn với nhóm', async () => {
  const u = userEvent.setup()
  const writes = mock({ 'GET /admin/cms/banks/1': () => paper(1, 'LISTENING', 'READING') })
  renderAt('/quan-tri/dau-vao/ca-thi/3')
  await u.click(await screen.findByRole('button', { name: 'Sửa' }))
  const dialog = within(screen.getByRole('dialog'))
  const listening = await dialog.findByRole('checkbox', { name: 'Nghe' })
  listening.focus()
  await u.keyboard(' ')
  expect(listening).not.toBeChecked()
  expect(listening).toHaveFocus()
  dialog.getByRole('button', { name: 'Đưa Đọc lên' }).focus()
  await u.keyboard('{Enter}')
  expect(dialog.getByRole('checkbox', { name: 'Nghe' })).not.toBeChecked()
  expect(dialog.getByRole('button', { name: 'Đưa Đọc lên' })).toHaveFocus()
  await u.click(dialog.getByRole('checkbox', { name: 'Đọc' }))
  await u.click(dialog.getByRole('button', { name: 'Lưu' }))
  expect(dialog.getByRole('group', { name: 'Kỹ năng và thứ tự' })).toHaveAccessibleDescription('Chọn ít nhất 1 kỹ năng')
  expect(writes).toHaveLength(0)
  await u.click(dialog.getByRole('checkbox', { name: 'Đọc' }))
  await u.click(dialog.getByRole('button', { name: 'Lưu' }))
  await waitFor(() => expect(writes).toHaveLength(1))
  expect(writes[0].skills).toEqual(['READING'])
})

test.each([['GRADING', ['WRITING']], ['DONE', []]])('trang kết quả, lượt thiếu kỹ năng %s: không có chữ null', async (status, pendingSkills) => {
  const manual = { WRITING: pendingSkills.length ? { band: null, comment: null } : { band: 6, percent: null, level: null, comment: null } }
  mock({ 'GET /admin/placement/results/9': () => json(200, {
    id: 9, fullName: 'Lê An', phone: '0901234567', testId: 1, testTitle: 'Đề 1', kind: 'IELTS', guest: true, status, startedAt: '2026-12-25T01:00:00Z', submittedAt: '2026-12-25T01:30:00Z',
    overallBand: null, overallLevel: null, skills: {}, manualSkills: manual, pendingSkills, partial: true, session: { id: 3, name: 'Ca tối' },
  }) }, ['student.view'])
  renderAt('/quan-tri/dau-vao/ket-qua/9')
  expect(await screen.findByText('Chỉ làm một số kỹ năng')).toBeInTheDocument()
  expect(screen.getByRole('main').textContent).not.toMatch(/null|undefined|NaN/)
})

test('không tải được chi tiết đề: báo lỗi, thử lại thì hiện ô chọn; phần tắt không đánh số', async () => {
  const u = userEvent.setup()
  let load = () => json(500, { error: { code: 'x', message: 'x' } })
  mock({ 'GET /admin/cms/banks/1': () => load() })
  renderAt('/quan-tri/dau-vao/ca-thi/3')
  await u.click(await screen.findByRole('button', { name: 'Sửa' }))
  const dialog = within(screen.getByRole('dialog'))
  expect(await dialog.findByText('Không tải được kỹ năng của đề.', undefined, { timeout: 4000 })).toBeInTheDocument()
  load = () => paper(1, 'LISTENING', 'READING')
  await u.click(dialog.getByRole('button', { name: 'Thử lại' }))
  await u.click(await dialog.findByRole('checkbox', { name: 'Nghe' }))
  expect(dialog.getByText('1. Đọc')).toBeInTheDocument()
  expect(dialog.getByText('Nghe')).toBeInTheDocument()
})
