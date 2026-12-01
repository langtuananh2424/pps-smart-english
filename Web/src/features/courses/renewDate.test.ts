import { expect, test } from 'vitest'
import { newExpiry } from './renewDate'

const now = Date.parse('2026-12-01T00:00:00Z')
test('còn hạn: cộng dồn', () => expect(newExpiry('2026-12-11T00:00:00Z', 180, now).toISOString()).toBe('2027-06-09T00:00:00.000Z'))
test('đã hết hạn: tính từ hôm nay', () => expect(newExpiry('2026-01-01T00:00:00Z', 10, now).toISOString()).toBe('2026-12-11T00:00:00.000Z'))
test('không có hạn: từ hôm nay', () => expect(newExpiry(null, 10, now).toISOString()).toBe('2026-12-11T00:00:00.000Z'))
