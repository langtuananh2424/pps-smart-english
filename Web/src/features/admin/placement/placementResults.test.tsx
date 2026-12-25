import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../../lib/api'
import { auth, json, mockApi, renderAt } from '../../../testUtils'
import { staffGroups, staffHomePath } from '../menu'

// FR-ADM-06 (D-262): màn Kết quả đầu vào.
const LIST = '/quan-tri/dau-vao/ket-qua'
const row = { id: 9, fullName: 'Nguyễn An', phoneMasked: '090***4567', testId: 1, testTitle: 'IELTS 1', kind: 'IELTS', guest: true, status: 'DONE', startedAt: '2026-12-25T01:00:00Z', submittedAt: '2026-12-25T01:30:00Z', overallBand: 4.5, overallLevel: null }
const old = { ...row, id: 8, fullName: null, phoneMasked: null, guest: false, status: 'IN_PROGRESS', overallBand: null }
const base = (perms: string[]) => ({
  '/api/auth/refresh': () => json(200, { ...auth, user: { ...auth.user, role: 'TEACHER' } }),
  '/api/me/permissions': () => json(200, { permissions: perms }),
  '/api/admin/placement/results/tests': () => json(200, [{ id: 1, title: 'IELTS 1' }]),
})
// URL có tham số lọc, phân trang: khớp theo phần đường dẫn.
function mockList(perms: string[]) {
  const urls: string[] = []
  const handlers: Record<string, () => Response> = base(perms)
  vi.stubGlobal('fetch', async (url: string) => {
    if (url.startsWith('/api/admin/placement/sessions?')) return json(200, { data: [], nextCursor: null, total: 0 })
    if (url.startsWith('/api/admin/placement/results?')) {
      urls.push(url)
      return json(200, { data: [row, old], nextCursor: null, total: 2 })
    }
    return handlers[url]?.() ?? json(404)
  })
  return urls
}

beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

test('giáo viên: danh sách che số, lượt cũ chưa có tên, link sang chi tiết', async () => {
  mockList(['class.teach', 'placement.grade'])
  renderAt(LIST)
  const table = within(await screen.findByRole('table', { name: 'Kết quả đầu vào' }))
  expect(table.getByText('090***4567')).toBeInTheDocument()
  expect(table.getByText('Band 4.5')).toBeInTheDocument()
  expect(table.getByText('Chưa có tên')).toBeInTheDocument()
  expect(table.getAllByText('Học viên')).toHaveLength(1)
  expect(table.getByRole('link', { name: /Nguyễn An/ })).toHaveAttribute('href', `${LIST}/9`)
})

test('tìm và lọc gửi đúng tham số', async () => {
  const u = userEvent.setup()
  const urls = mockList(['student.view'])
  renderAt(LIST)
  await screen.findByRole('option', { name: 'IELTS 1' })
  await u.selectOptions(screen.getByRole('combobox', { name: 'Đề' }), '1')
  await u.selectOptions(screen.getByRole('combobox', { name: 'Trạng thái' }), 'GRADING')
  await u.type(screen.getByRole('searchbox', { name: 'Tìm người làm' }), '0901')
  await waitFor(() => {
    const q = new URL(urls.at(-1)!, 'http://x').searchParams
    expect([q.get('testId'), q.get('status'), q.get('q'), q.get('page')]).toEqual(['1', 'GRADING', '0901', '1'])
  })
})

test('chi tiết: số đủ là link gọi, có từng kỹ năng', async () => {
  const skills = { READING: { correct: 3, total: 4, percent: 75, band: 5, level: null } }
  mockApi({ ...base(['student.view']), '/api/admin/placement/results/9': () => json(200, { ...row, phone: '0901234567', skills }) })
  renderAt(`${LIST}/9`)
  expect(await screen.findByRole('link', { name: '0901234567' })).toHaveAttribute('href', 'tel:0901234567')
  expect(screen.getByRole('heading', { name: 'Nguyễn An' })).toBeInTheDocument()
  const table = within(screen.getByRole('table', { name: 'Kết quả từng kỹ năng' }))
  expect(table.getByText('3/4')).toBeInTheDocument()
  expect(table.getByText('Band 5.0')).toBeInTheDocument()
})

test('lỗi máy chủ thì thử lại được; không có lượt thì báo rỗng', async () => {
  const u = userEvent.setup()
  let fail = true
  const handlers: Record<string, () => Response> = base(['placement.grade'])
  vi.stubGlobal('fetch', async (url: string) => {
    if (url.startsWith('/api/admin/placement/results?')) return fail ? json(500, { error: { code: 'x', message: 'x' } }) : json(200, { data: [], nextCursor: null, total: 0 })
    return handlers[url]?.() ?? json(404)
  })
  renderAt(LIST)
  const retry = await screen.findByRole('button', { name: 'Thử lại' }, { timeout: 5000 })
  fail = false
  await u.click(retry)
  expect(await screen.findByText('Không có lượt làm nào khớp bộ lọc.')).toBeInTheDocument()
})

test('thiếu quyền thì chặn, không gọi API kết quả', async () => {
  const calls = mockApi(base(['order.view']))
  renderAt(LIST)
  expect(await screen.findByRole('heading', { name: 'Không có quyền truy cập' })).toBeInTheDocument()
  expect(calls.some((url) => url.startsWith('/api/admin/placement'))).toBe(false)
})

test('menu: giáo viên thấy mục ở Vận hành và vẫn về /giang-day', () => {
  const perms = new Set(['class.teach', 'placement.grade'])
  expect(staffGroups(perms).find((g) => g.id === 'ops')?.items.map((i) => i.label)).toEqual(['Chấm đầu vào', 'Kết quả đầu vào'])
  expect(staffHomePath(perms)).toBe('/giang-day')
})
