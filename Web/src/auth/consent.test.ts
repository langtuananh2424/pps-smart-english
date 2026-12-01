import { isMinor, todayIso } from './consent'

afterEach(() => vi.useRealTimers())

// 2026-06-01 20:00 UTC = 03:00 ngày 2 tháng 6 giờ VN, dù máy ở múi giờ nào.
test('tuổi và ngày hôm nay tính theo giờ VN', () => {
  vi.useFakeTimers()
  vi.setSystemTime(new Date('2026-06-01T20:00:00Z'))
  expect(todayIso()).toBe('2026-06-02')
  expect(isMinor('2008-06-02')).toBe(false) // đúng sinh nhật 18 theo giờ VN
  expect(isMinor('2008-06-03')).toBe(true)
})
