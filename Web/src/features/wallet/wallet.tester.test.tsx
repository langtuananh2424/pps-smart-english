import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../lib/api'
import { auth, json, mockApi, renderAt } from '../../testUtils'

const base = { '/api/auth/refresh': () => json(200, auth), '/api/me': () => json(200, { displayName: 'Lan' }) }
const course = (remaining: number) => ({ courseId: 1, courseTitle: 'IELTS 1', period: 'WEEK', quota: 20, used: 20 - remaining, remaining, resetsAt: '2026-12-07T17:00:00Z' })
const row = (id: number, at: string, source: 'PERIODIC' | 'POOL', delta: number, label = 'Chấm bài viết') =>
  ({ id, at, reason: delta > 0 ? 'PURCHASE' : 'GRADING', label, source, delta, courseId: source === 'PERIODIC' ? 1 : null, courseTitle: source === 'PERIODIC' ? 'IELTS 1' : null })
const history = (data: unknown[]) => ({ ...base, '/api/me/quota/history?limit=20': () => json(200, { data, nextCursor: null }) })

beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

describe('ví: chưa có lượt và đã dùng hết là hai trạng thái khác nhau', () => {
  test('tài khoản mới (pool 0, chưa có khóa): "chưa có lượt", mời xem khóa học, không nói "dùng hết"', async () => {
    mockApi({ ...base, '/api/me/quota': () => json(200, { pool: 0, courses: [] }) })
    renderAt('/vi-luot')
    expect(await screen.findByText('Bạn chưa có lượt chấm')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Xem khóa học' })).toHaveAttribute('href', '/khoa-hoc')
    expect(screen.getByRole('link', { name: 'Mua thêm lượt' })).toHaveAttribute('href', '/vi-luot/mua-them')
    expect(screen.queryByText('Bạn đã dùng hết lượt')).not.toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Để sau' })).not.toBeInTheDocument()
  })

  test('có khóa nhưng dùng hết (pool 0, remaining 0): thẻ "dùng hết" có "Để sau" về trang chủ, là thẻ đứng riêng, không kèm danh sách khóa', async () => {
    mockApi({ ...base, '/api/me/quota': () => json(200, { pool: 0, courses: [course(0)] }) })
    renderAt('/vi-luot')
    expect(await screen.findByText('Bạn đã dùng hết lượt')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Để sau' })).toHaveAttribute('href', '/')
    expect(screen.queryByText('Còn 0/20 lượt tuần này')).not.toBeInTheDocument()
    expect(screen.queryByText('Bạn chưa có lượt chấm')).not.toBeInTheDocument()
  })

  test('chưa có khóa nhưng còn lượt mua thêm: không hiện thẻ trạng thái nào', async () => {
    mockApi({ ...base, '/api/me/quota': () => json(200, { pool: 7, courses: [] }) })
    renderAt('/vi-luot')
    expect(await screen.findByText('Lượt mua thêm: 7')).toBeInTheDocument()
    expect(screen.queryByText('Bạn chưa có lượt chấm')).not.toBeInTheDocument()
    expect(screen.queryByText('Bạn đã dùng hết lượt')).not.toBeInTheDocument()
  })

  test('còn lượt khóa, pool 0: không phải "dùng hết"', async () => {
    mockApi({ ...base, '/api/me/quota': () => json(200, { pool: 0, courses: [course(3)] }) })
    renderAt('/vi-luot')
    expect(await screen.findByText('Còn 3/20 lượt tuần này')).toBeInTheDocument()
    expect(screen.queryByText('Bạn đã dùng hết lượt')).not.toBeInTheDocument()
  })
})

describe('lịch sử: nhóm theo ngày VN, chip lọc', () => {
  test('nhóm theo ngày giờ Việt Nam: 23:30 VN và 00:30 VN hôm sau nằm hai nhóm; Hôm nay/Hôm qua', async () => {
    const now = Date.now()
    mockApi(history([
      row(4, new Date(now).toISOString(), 'POOL', -1, 'Dòng hôm nay'),
      row(3, new Date(now - 86_400_000).toISOString(), 'POOL', -1, 'Dòng hôm qua'),
      row(2, '2026-11-20T17:30:00Z', 'PERIODIC', -2, 'Sau nửa đêm VN'), // 00:30 ngày 21/11 giờ VN
      row(1, '2026-11-20T16:30:00Z', 'POOL', 5, 'Trước nửa đêm VN'), // 23:30 ngày 20/11 giờ VN
    ]))
    renderAt('/vi-luot/lich-su')
    const today = await screen.findByRole('region', { name: 'Hôm nay' })
    expect(within(today).getByText('Dòng hôm nay')).toBeInTheDocument()
    expect(within(screen.getByRole('region', { name: 'Hôm qua' })).getByText('Dòng hôm qua')).toBeInTheDocument()
    const d21 = screen.getByRole('region', { name: '21/11/2026' })
    const d20 = screen.getByRole('region', { name: '20/11/2026' })
    expect(within(d21).getByText('Sau nửa đêm VN')).toBeInTheDocument()
    expect(within(d21).getByText(/00:30/)).toBeInTheDocument()
    expect(within(d20).getByText('Trước nửa đêm VN')).toBeInTheDocument()
    expect(within(d20).getByText(/23:30/)).toBeInTheDocument()
    expect(within(d20).getByText('+5 lượt')).toBeInTheDocument()
    expect(within(d21).getByText('−2 lượt')).toBeInTheDocument()
  })

  test('chip lọc theo nguồn: chỉ hiện dòng đúng nguồn, aria-pressed, mục rỗng có câu báo', async () => {
    mockApi(history([
      row(2, '2026-11-21T03:00:00Z', 'PERIODIC', -2, 'Trừ lượt khóa'),
      row(1, '2026-11-20T03:00:00Z', 'POOL', 20, 'Mua gói 20 lượt'),
    ]))
    renderAt('/vi-luot/lich-su')
    expect(await screen.findByText('Trừ lượt khóa')).toBeInTheDocument()
    const group = screen.getByRole('group', { name: 'Lọc theo nguồn lượt' })
    expect(within(group).getByRole('button', { name: 'Tất cả' })).toHaveAttribute('aria-pressed', 'true')

    await userEvent.click(within(group).getByRole('button', { name: 'Lượt mua thêm' }))
    expect(within(group).getByRole('button', { name: 'Lượt mua thêm' })).toHaveAttribute('aria-pressed', 'true')
    expect(within(group).getByRole('button', { name: 'Tất cả' })).toHaveAttribute('aria-pressed', 'false')
    expect(screen.getByText('Mua gói 20 lượt')).toBeInTheDocument()
    expect(screen.queryByText('Trừ lượt khóa')).not.toBeInTheDocument()
    expect(screen.queryByRole('region', { name: '21/11/2026' })).not.toBeInTheDocument()

    await userEvent.click(within(group).getByRole('button', { name: 'Lượt định kỳ' }))
    expect(screen.getByText('Trừ lượt khóa')).toBeInTheDocument()
    expect(screen.queryByText('Mua gói 20 lượt')).not.toBeInTheDocument()

    await userEvent.click(within(group).getByRole('button', { name: 'Tất cả' }))
    expect(screen.getByText('Trừ lượt khóa')).toBeInTheDocument()
    expect(screen.getByText('Mua gói 20 lượt')).toBeInTheDocument()
  })

  test('chip không có dòng nào: hiện câu báo mục rỗng, không hiện trạng thái rỗng toàn trang', async () => {
    mockApi(history([row(1, '2026-11-20T03:00:00Z', 'POOL', 20, 'Mua gói 20 lượt')]))
    renderAt('/vi-luot/lich-su')
    await userEvent.click(await screen.findByRole('button', { name: 'Lượt định kỳ' }))
    expect(screen.getByText('Chưa có dòng nào ở mục này.')).toBeInTheDocument()
    expect(screen.queryByText('Chưa dùng lượt nào')).not.toBeInTheDocument()
  })

  test('lịch sử rỗng: nút "Làm bài tập" tới /bai-tap, không có chip lọc', async () => {
    mockApi(history([]))
    renderAt('/vi-luot/lich-su')
    expect(await screen.findByRole('link', { name: 'Làm bài tập' })).toHaveAttribute('href', '/bai-tap')
    expect(screen.queryByRole('group', { name: 'Lọc theo nguồn lượt' })).not.toBeInTheDocument()
  })
})
