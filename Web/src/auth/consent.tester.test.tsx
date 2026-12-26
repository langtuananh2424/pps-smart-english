import { fireEvent, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../lib/api'
import { apiError, mockApi, renderAt } from '../testUtils'
import { consentPayload, isMinor, parseDob } from './consent'

// Tester FR-AUTH-01 (D-129): biên tuổi phía web và lỗi backend lệch nhóm tuổi.
beforeEach(() => setAccessToken(null))
afterEach(() => {
  vi.unstubAllGlobals()
  vi.useRealTimers()
})

const at = (iso: string) => vi.useFakeTimers({ now: new Date(iso), toFake: ['Date'] })

test('đúng sinh nhật 18 hôm nay là người lớn; hôm sau sinh nhật mới đủ 18 thì còn là trẻ vị thành niên', () => {
  at('2026-12-01T10:00:00')
  expect(isMinor('2008-12-01')).toBe(false)
  expect(isMinor('2008-12-02')).toBe(true)
  expect(consentPayload({ dateOfBirth: '2008-12-01', termsAccepted: true, guardianConsent: true })).toEqual({ dateOfBirth: '2008-12-01', termsAccepted: true })
})

test('sinh 29/02: 28/02 năm thường chưa đủ 18, 01/03 đủ 18; 29/02 năm thường không hợp lệ', () => {
  at('2026-02-28T10:00:00')
  expect(isMinor('2008-02-29')).toBe(true)
  vi.setSystemTime(new Date('2026-03-01T10:00:00'))
  expect(isMinor('2008-02-29')).toBe(false)
  expect(parseDob('2007-02-29')).toEqual({ error: 'Ngày sinh không hợp lệ' })
  expect(parseDob('1906-03-01')).toEqual({ age: 120 })
  expect(parseDob('1906-03-02')).toEqual({ age: 119 })
  expect(parseDob('1905-02-28')).toEqual({ error: 'Ngày sinh không hợp lệ' })
})

// Web tính tuổi theo ngày của máy, backend theo giờ VN (ConsentPolicy.VN): lệch nhóm tuổi thì backend trả lỗi ở ô tick đang ẩn.
test('backend báo lỗi ở ô tick của nhóm tuổi kia thì người dùng vẫn thấy thông báo', async () => {
  mockApi({ '/api/auth/register': () => apiError(400, 'Dữ liệu không hợp lệ', { termsAccepted: 'Cần đồng ý điều khoản sử dụng' }) })
  renderAt('/dang-ky')
  const user = userEvent.setup()
  await user.type(await screen.findByLabelText('Tên hiển thị'), 'Lan')
  await user.type(screen.getByLabelText('Tên đăng nhập'), 'lan.anh')
  await user.type(screen.getByLabelText('Email (không bắt buộc)'), 'lan@example.com')
  await user.type(screen.getByLabelText('Mật khẩu'), 'matkhau123')
  await user.type(screen.getByLabelText('Nhập lại mật khẩu'), 'matkhau123')
  fireEvent.change(screen.getByLabelText('Ngày sinh'), { target: { value: '2012-05-05' } })
  await user.click(await screen.findByRole('checkbox'))
  await user.click(screen.getByRole('button', { name: 'Đăng ký' }))
  expect(await screen.findByText('Cần đồng ý điều khoản sử dụng', {}, { timeout: 2000 })).toBeVisible()
})
