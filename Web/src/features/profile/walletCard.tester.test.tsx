import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../lib/api'
import { apiError, auth, json, mockApi, renderAt } from '../../testUtils'

const me = { id: 1, email: 'minh.anh@example.com', emailVerified: true, role: 'STUDENT', displayName: 'Minh Anh', selfLevel: 'TRUNG_CAP' }
const c = (courseId: number, quota: number, remaining: number) =>
  ({ courseId, courseTitle: 'K' + courseId, period: 'WEEK', quota, used: quota - remaining, remaining, resetsAt: '2026-12-07T17:00:00Z' })
const base = {
  '/api/auth/refresh': () => json(200, auth),
  '/api/me': () => json(200, me),
  '/api/me/courses': () => json(200, []),
  '/api/me/goals': () => json(200, []),
}
const card = async (quota: () => Response) => {
  mockApi({ ...base, '/api/me/quota': quota })
  renderAt('/ho-so')
  return screen.findByRole('region', { name: 'Ví lượt chấm' })
}
const total = async (q: unknown) => (await within(await card(() => json(200, q))).findByText(/^\d+$/, { selector: 'strong' })).textContent

beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

describe('thẻ ví: lượt mua thêm', () => {
  test('không có khóa, pool 0: Còn 0 lượt', async () => expect(await total({ pool: 0, courses: [] })).toBe('0'))
  test('không có khóa, chỉ pool: bằng pool', async () => expect(await total({ pool: 7, courses: [] })).toBe('7'))
  test('khóa hạn mức 0 cộng pool: không NaN', async () => expect(await total({ pool: 3, courses: [c(1, 0, 0)] })).toBe('3'))
  test('nhiều khóa: không cộng thành tổng, chỉ hiện pool và khóa đầu', async () =>
    expect(await total({ pool: 50, courses: [c(1, 10, 0), c(2, 20, 4)] })).toBe('50'))
})

describe('thẻ ví: a11y', () => {
  test('link phủ thẻ nằm trong tiêu đề, không bọc hai nút; tên đọc rõ', async () => {
    const region = await card(() => json(200, { pool: 2, courses: [c(1, 10, 6)] }))
    const links = within(region).getAllByRole('link')
    expect(links.map((l) => [l.textContent, l.getAttribute('href')])).toEqual([
      ['Ví lượt chấm', '/vi-luot'],
      ['Mua thêm', '/vi-luot/mua-them'],
      ['Lịch sử', '/vi-luot/lich-su'],
    ])
    // không lồng link: hai nút không phải con của link phủ
    expect(links[0].querySelector('a')).toBeNull()
    expect(links[1].closest('a')).toBe(links[1])
    // hai nút nằm trên lớp ::after của link phủ
    expect(links[1]).toHaveClass('relative', 'z-10')
    expect(links[2]).toHaveClass('relative', 'z-10')
    expect(links[0].closest('h2')).not.toBeNull()
    expect(region).toHaveClass('relative')
  })

  test('thứ tự Tab: Ví lượt chấm → Mua thêm → Lịch sử', async () => {
    const region = await card(() => json(200, { pool: 2, courses: [] }))
    await within(region).findByText('2')
    const [wallet, buy, hist] = within(region).getAllByRole('link')
    wallet.focus()
    await userEvent.tab()
    expect(buy).toHaveFocus()
    await userEvent.tab()
    expect(hist).toHaveFocus()
  })

  test('lỗi: nút Thử lại nổi trên lớp phủ, nằm giữa link ví và hai nút', async () => {
    const region = await card(() => apiError(404, 'x'))
    const retry = await within(region).findByRole('button', { name: 'Thử lại' })
    expect(retry.closest('[role="alert"]')).toHaveClass('relative', 'z-10')
    const [wallet, buy] = within(region).getAllByRole('link')
    wallet.focus()
    await userEvent.tab()
    expect(retry).toHaveFocus()
    await userEvent.tab()
    expect(buy).toHaveFocus()
  })
})
