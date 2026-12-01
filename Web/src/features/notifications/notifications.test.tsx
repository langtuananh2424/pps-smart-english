import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../lib/api'
import { auth, json, mockApi, renderAt } from '../../testUtils'
import { timeAgo } from './NotificationList'

const n = (id: number, readAt: string | null) => ({ id, type: 'EXERCISE_GRADED', createdAt: new Date().toISOString(), readAt, payload: { title: `Tin ${id}`, body: 'Mô tả', url: '/ho-so' } })
const setup = (data: unknown[]) => {
  setAccessToken('t')
  return mockApi({
    '/api/auth/refresh': () => json(200, auth),
    '/api/me/notifications?limit=20': () => json(200, { data, nextCursor: null }),
    '/api/me/notifications/unread-count': () => json(200, { count: data.filter((d: any) => !d.readAt).length }),
    '/api/me/notifications/read-all': () => json(204),
    '/api/me/notifications/1/read': () => json(204),
  })
}

test('timeAgo', () => {
  const now = Date.now()
  expect(timeAgo(new Date(now - 5 * 60000).toISOString(), now)).toBe('5 phút trước')
  expect(timeAgo(new Date(now - 3 * 3600000).toISOString(), now)).toBe('3 giờ trước')
})

test('danh sách: đọc một tin rồi mở đường dẫn', async () => {
  const calls = setup([n(1, null), n(2, 'x')])
  const router = renderAt('/thong-bao')
  await userEvent.click(await screen.findByRole('button', { name: /Tin 1/ }))
  expect(calls).toContain('/api/me/notifications/1/read')
  expect(router.state.location.pathname).toBe('/ho-so')
})

test('danh sách rỗng hiện trạng thái rỗng', async () => {
  setup([])
  renderAt('/thong-bao')
  expect(await screen.findByText('Chưa có thông báo')).toBeInTheDocument()
})

test('cài đặt: trình duyệt không hỗ trợ push', async () => {
  setup([])
  renderAt('/thong-bao/cai-dat')
  expect(await screen.findByText(/chưa hỗ trợ thông báo đẩy/)).toBeInTheDocument()
  expect(screen.getAllByRole('checkbox')).toHaveLength(4)
})
