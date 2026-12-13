import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../lib/api'
import { mockApi, renderAt } from '../../testUtils'

beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

test('trang điều khoản công khai, chưa có nội dung thì báo đang hoàn thiện kèm phiên bản', async () => {
  mockApi({})
  renderAt('/dieu-khoan')
  expect(await screen.findByRole('heading', { name: 'Điều khoản sử dụng', level: 1 })).toBeInTheDocument()
  expect(screen.getByText(/Phiên bản adult-1/)).toBeInTheDocument()
  expect(screen.getByRole('status')).toHaveTextContent(/đang được bộ phận pháp chế hoàn thiện/)
})

test('?nhom=duoi-18 mở bộ cho người dưới 18 tuổi; đổi tab cập nhật đường dẫn', async () => {
  mockApi({})
  const router = renderAt('/dieu-khoan?nhom=duoi-18')
  expect(await screen.findByRole('heading', { name: 'Điều khoản dành cho người dưới 18 tuổi' })).toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'Dưới 18 tuổi' })).toHaveAttribute('aria-pressed', 'true')
  await userEvent.click(screen.getByRole('button', { name: 'Từ 18 tuổi' }))
  expect(screen.getByRole('heading', { name: 'Điều khoản sử dụng', level: 1 })).toBeInTheDocument()
  expect(router.state.location.search).toBe('')
})
