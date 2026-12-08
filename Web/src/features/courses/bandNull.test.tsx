import { screen } from '@testing-library/react'
import { setAccessToken } from '../../lib/api'
import { auth, json, mockApi, renderAt } from '../../testUtils'
import { bandRange } from './format'

// Khóa chưa cấu hình band (backend cho phép null) không được làm sập danh sách.
const noBand = { slug: 'nb', title: 'Khóa chưa có band', description: 'Mô tả', targetType: 'IELTS', bandFrom: null, bandTo: null, trialLessonCount: 0, priceFromVnd: 1000000, levelCount: 1, lessonCount: 3 }

beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

test('bandRange trả null khi thiếu một đầu', () => {
  expect(bandRange(null, 6)).toBeNull()
  expect(bandRange(5, null)).toBeNull()
  expect(bandRange(5, 6.5)).toBe('5.0 → 6.5')
})

test('trang khóa học render khóa không band, không có chip band', async () => {
  mockApi({
    '/api/auth/refresh': () => json(200, auth),
    '/api/me': () => json(200, { displayName: 'Lan' }),
    '/api/me/courses': () => json(200, []),
    '/api/me/qa': () => json(204),
    '/api/catalog/courses': () => json(200, [noBand]),
  })
  renderAt('/khoa-hoc')
  expect(await screen.findByRole('heading', { name: 'Khóa chưa có band' })).toBeInTheDocument()
  expect(screen.getByRole('heading', { name: 'Khóa chưa có band' }).closest('article')).not.toHaveTextContent(/\d → \d/)
})
