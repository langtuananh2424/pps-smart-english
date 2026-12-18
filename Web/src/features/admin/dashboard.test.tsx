import { fireEvent, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../lib/api'
import { auth, json, mockApi, renderAt } from '../../testUtils'

// Màn Tổng quan (FR-ADM-03).
const base = (list: string[]) => ({ '/api/auth/refresh': () => json(200, auth), '/api/me/permissions': () => json(200, { permissions: list }) })
const isoDay = (d: Date) => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
const urlFor = (n: number) => {
  const from = isoDay(new Date(Date.now() - (n - 1) * 86_400_000))
  const to = isoDay(new Date())
  return { from, to, url: `/api/admin/reports/dashboard?from=${from}&to=${to}` }
}

const report = (from: string, to: string, over = {}) => ({
  from,
  to,
  timezone: 'Asia/Ho_Chi_Minh',
  generatedAt: '2026-12-13T03:00:00Z',
  users: { registered: 12, verified: 9, daily: [{ date: to, registered: 12, verified: 9 }] },
  conversion: { cohortSize: 10, paidUsers: 3, paidRatePercent: 30, activationLinkUsers: 2 },
  revenue: {
    totalVnd: 1589000,
    products: [
      { productId: 2, name: 'Thêm 50 lượt', type: 'AI_ADDON', unitsSold: 1, revenueVnd: 99000 },
      { productId: 1, name: 'IELTS Foundation 6 tháng', type: 'LEVEL', unitsSold: 1, revenueVnd: 1490000 },
    ],
    daily: [{ date: to, revenueVnd: 1589000 }],
  },
  aiCost: {
    totalUsd: 1.5,
    totalVnd: null,
    usdVndRate: null,
    inputTokens: 1000,
    outputTokens: 500,
    cacheReadTokens: 200,
    cacheWriteTokens: 0,
    kinds: [{ kind: 'WRITING_GRADE', jobs: 4, costUsd: 1.5, costVnd: null }],
  },
  ...over,
})

beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

describe('Tổng quan', () => {
  test('mặc định 30 ngày: hiện chỉ số, doanh thu theo gói và chi phí AI theo USD khi chưa có tỷ giá', async () => {
    const r = urlFor(30)
    mockApi({ ...base(['report.view']), [r.url]: () => json(200, report(r.from, r.to)) })
    renderAt('/quan-tri/tong-quan')
    expect(await screen.findByRole('heading', { name: 'Tổng quan', level: 1 })).toBeInTheDocument()
    expect(await screen.findByText('9 người đã xác thực email')).toBeInTheDocument()
    expect(screen.getAllByText('1.589.000 ₫').length).toBeGreaterThan(0)
    expect(screen.getByText('30%')).toBeInTheDocument()
    expect(screen.getByText('3/10 học viên mới đã thanh toán')).toBeInTheDocument()
    expect(screen.getByText('Chưa khai báo tỷ giá nên hiện theo USD')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: '30 ngày qua' })).toHaveAttribute('aria-pressed', 'true')

    const products = screen.getByRole('table', { name: 'Doanh thu theo gói' })
    const rows = within(products).getAllByRole('row').slice(1)
    // gói doanh thu cao đứng trước
    expect(rows[0]).toHaveTextContent('IELTS Foundation 6 tháng')
    expect(rows[0]).toHaveTextContent('Gói khóa học')
    expect(rows[1]).toHaveTextContent('Gói lượt chấm AI')
    const ai = screen.getByRole('table', { name: 'Chi phí AI theo tác vụ' })
    expect(within(ai).getByText('Chấm bài viết')).toBeInTheDocument()
    // biểu đồ có bản dạng bảng cho trình đọc màn hình
    expect(screen.getAllByText('Xem dạng bảng')).toHaveLength(2)
  })

  test('đổi sang 7 ngày qua thì tải lại theo khoảng mới', async () => {
    const r30 = urlFor(30)
    const r7 = urlFor(7)
    const calls = mockApi({
      ...base(['report.view']),
      [r30.url]: () => json(200, report(r30.from, r30.to)),
      [r7.url]: () => json(200, report(r7.from, r7.to, { users: { registered: 0, verified: 0, daily: [] } })),
    })
    renderAt('/quan-tri/tong-quan')
    await screen.findByText('9 người đã xác thực email')
    await userEvent.click(screen.getByRole('button', { name: '7 ngày qua' }))
    expect(await screen.findByText('0 người đã xác thực email')).toBeInTheDocument()
    expect(calls).toContain(r7.url)
  })

  test('khoảng tùy chọn sai thì báo lỗi và không gọi API', async () => {
    const r = urlFor(30)
    const calls = mockApi({ ...base(['report.view']), [r.url]: () => json(200, report(r.from, r.to)) })
    renderAt('/quan-tri/tong-quan')
    await screen.findByText('9 người đã xác thực email')
    await userEvent.click(screen.getByRole('button', { name: 'Tùy chọn' }))
    fireEvent.change(screen.getByLabelText('Từ ngày'), { target: { value: '2099-01-01' } })
    expect(await screen.findByRole('alert')).toHaveTextContent('Ngày kết thúc phải sau hoặc bằng ngày bắt đầu')
    expect(screen.getByLabelText('Đến ngày')).toHaveAttribute('aria-invalid', 'true')
    fireEvent.change(screen.getByLabelText('Từ ngày'), { target: { value: '2020-01-01' } })
    expect(await screen.findByRole('alert')).toHaveTextContent('Chọn tối đa 366 ngày')
    expect(calls.filter((u) => u.startsWith('/api/admin/reports/dashboard'))).toEqual([r.url])
  })

  test('khoảng không có dữ liệu hiện thông báo trống', async () => {
    const r = urlFor(30)
    const empty = report(r.from, r.to, {
      users: { registered: 0, verified: 0, daily: [] },
      conversion: { cohortSize: 0, paidUsers: 0, paidRatePercent: null, activationLinkUsers: 0 },
      revenue: { totalVnd: 0, products: [], daily: [] },
      aiCost: { totalUsd: 0, totalVnd: 0, usdVndRate: 25000, inputTokens: 0, outputTokens: 0, cacheReadTokens: 0, cacheWriteTokens: 0, kinds: [] },
    })
    mockApi({ ...base(['report.view']), [r.url]: () => json(200, empty) })
    renderAt('/quan-tri/tong-quan')
    expect(await screen.findByText(/Chưa có người dùng mới, đơn đã thanh toán hay lượt chấm AI nào/)).toBeInTheDocument()
    expect(screen.getByText('Chưa có học viên mới trong khoảng này')).toBeInTheDocument()
    expect(screen.getByText('Chưa có đơn nào được thanh toán trong khoảng này.')).toBeInTheDocument()
  })

  test('bộ chọn khoảng thời gian là một nhóm có tên, mỗi nút aria-pressed, chỉ một nút đang chọn', async () => {
    const r = urlFor(30)
    mockApi({ ...base(['report.view']), [r.url]: () => json(200, report(r.from, r.to)) })
    renderAt('/quan-tri/tong-quan')
    await screen.findByText('9 người đã xác thực email')
    const group = screen.getByRole('group', { name: 'Khoảng thời gian' })
    const btns = within(group).getAllByRole('button')
    expect(btns.map((b) => b.textContent)).toEqual(['7 ngày qua', '30 ngày qua', '90 ngày qua', 'Tùy chọn'])
    expect(btns.filter((b) => b.getAttribute('aria-pressed') === 'true').map((b) => b.textContent)).toEqual(['30 ngày qua'])
    expect(btns.every((b) => b.className.includes('min-h-12'))).toBe(true)
  })

  test('biểu đồ có dữ liệu thì vẽ hình, không hiện trạng thái trống', async () => {
    const r = urlFor(30)
    mockApi({ ...base(['report.view']), [r.url]: () => json(200, report(r.from, r.to)) })
    renderAt('/quan-tri/tong-quan')
    await screen.findByText('9 người đã xác thực email')
    expect(screen.getByRole('img', { name: /Người dùng mới theo ngày, tổng 12/ })).toBeInTheDocument()
    expect(screen.queryByText('Chưa có dữ liệu trong khoảng thời gian này')).toBeNull()
  })

  test('mọi giá trị bằng 0 thì biểu đồ hiện trạng thái trống, vẫn có bảng thay thế', async () => {
    const r = urlFor(30)
    mockApi({ ...base(['report.view']), [r.url]: () => json(200, report(r.from, r.to, { users: { registered: 5, verified: 1, daily: [] } })) })
    renderAt('/quan-tri/tong-quan')
    expect(await screen.findByText('Chưa có dữ liệu trong khoảng thời gian này')).toBeInTheDocument()
    expect(screen.queryByRole('img', { name: /Người dùng mới theo ngày/ })).toBeNull()
    expect(screen.getAllByText('Xem dạng bảng')).toHaveLength(2)
  })

  test('lỗi máy chủ hiện nút thử lại, vẫn giữ tiêu đề', async () => {
    const r = urlFor(30)
    mockApi({ ...base(['report.view']), [r.url]: () => json(500, { error: { code: 'X', message: 'lỗi' } }) })
    renderAt('/quan-tri/tong-quan')
    expect(await screen.findByRole('button', { name: 'Thử lại' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Tổng quan', level: 1 })).toBeInTheDocument()
  })
})
