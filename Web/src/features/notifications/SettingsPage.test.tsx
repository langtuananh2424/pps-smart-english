import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { auth, json, mockApi, renderAt } from '../../testUtils'

const settingsPath = '/api/me/notification-settings'
const gradingLabel = 'Kết quả chấm và nhận xét'

function settings(gradingEnabled: boolean) {
  return [
    { group: 'REMINDERS', label: 'Nhắc học, chuỗi ngày và bài đến hạn', enabled: true },
    { group: 'GRADING', label: gradingLabel, enabled: gradingEnabled },
    { group: 'CLASS', label: 'Xếp lớp và thay đổi lịch', enabled: true },
    { group: 'SUPPORT', label: 'Đơn hàng và hỗ trợ', enabled: true },
  ]
}

function setup(handler: (body: unknown, init?: RequestInit) => Response) {
  mockApi({
    '/api/auth/refresh': () => json(200, auth),
    '/api/me/notifications?limit=20': () => json(200, { data: [], nextCursor: null }),
    '/api/me/notifications/unread-count': () => json(200, { count: 0 }),
    [settingsPath]: handler,
  })
  renderAt('/thong-bao/cai-dat')
}

test('tải bốn nhóm từ tài khoản khi trình duyệt không hỗ trợ push', async () => {
  const handler = vi.fn((_body: unknown, _init?: RequestInit) => json(200, settings(false)))
  setup(handler)

  expect(await screen.findByRole('checkbox', { name: gradingLabel })).not.toBeChecked()
  expect(screen.getAllByRole('checkbox')).toHaveLength(4)
  expect(screen.getByRole('checkbox', { name: 'Xếp lớp và thay đổi lịch' })).toBeChecked()
  expect(screen.getByText(/chưa hỗ trợ thông báo đẩy/)).toBeInTheDocument()
  expect(screen.getByText(/vẫn xem được tin trong mục Thông báo/)).toBeInTheDocument()
  expect(handler.mock.calls[0]?.[1]?.method ?? 'GET').toBe('GET')
})

test('bật và tắt bằng PUT, kể cả khi thao tác bằng bàn phím', async () => {
  const save = vi.fn()
    .mockReturnValueOnce(json(200, settings(false)))
    .mockReturnValueOnce(json(200, settings(true)))
  setup((body, init) => init?.method === 'PUT' ? save(body) : json(200, settings(true)))
  const user = userEvent.setup()
  const grading = await screen.findByRole('checkbox', { name: gradingLabel })

  grading.focus()
  await user.keyboard('[Space]')
  expect(save).toHaveBeenNthCalledWith(1, { group: 'GRADING', enabled: false })
  await waitFor(() => expect(grading).not.toBeChecked())
  await waitFor(() => expect(grading).toBeEnabled())

  await user.click(grading)
  expect(save).toHaveBeenNthCalledWith(2, { group: 'GRADING', enabled: true })
  await waitFor(() => expect(grading).toBeChecked())
})

test('lỗi mạng khi lưu giữ nguyên checkbox và báo lỗi', async () => {
  setup((_body, init) => {
    if (init?.method === 'PUT') throw new TypeError('Failed to fetch')
    return json(200, settings(true))
  })
  const grading = await screen.findByRole('checkbox', { name: gradingLabel })
  await userEvent.click(grading)

  expect(await screen.findByRole('alert')).toHaveTextContent('Không lưu được cài đặt.')
  expect(grading).toBeChecked()
  expect(grading).toBeEnabled()
})

test('tải cài đặt lỗi thì báo lỗi, bấm Tải lại thì hiện bốn nhóm', async () => {
  let n = 0
  setup(() => (n++ === 0 ? json(403, { error: { code: 'x', message: 'lỗi' } }) : json(200, settings(true))))
  const user = userEvent.setup()

  expect(await screen.findByText('Không tải được cài đặt.')).toBeInTheDocument()
  await user.click(screen.getByRole('button', { name: 'Tải lại' }))
  expect(await screen.findByRole('checkbox', { name: gradingLabel })).toBeChecked()
  expect(screen.getAllByRole('checkbox')).toHaveLength(4)
})

test('đang lưu thì khóa nhóm, bấm liên tiếp chỉ gửi một PUT; server 500 thì giữ trạng thái cũ', async () => {
  let release: (r: Response) => void = () => {}
  const puts: unknown[] = []
  setup((body, init) => {
    if (init?.method !== 'PUT') return json(200, settings(true))
    puts.push(body)
    return new Promise<Response>((r) => { release = r }) as unknown as Response
  })
  const user = userEvent.setup()
  const grading = await screen.findByRole('checkbox', { name: gradingLabel })

  await user.click(grading)
  await waitFor(() => expect(grading).toBeDisabled())
  await user.click(grading)
  expect(puts).toEqual([{ group: 'GRADING', enabled: false }])

  release(json(500, { error: { code: 'x', message: 'lỗi' } }))
  expect(await screen.findByText(/Không lưu được cài đặt/)).toBeInTheDocument()
  expect(grading).toBeChecked()
  expect(grading).toBeEnabled()
})
