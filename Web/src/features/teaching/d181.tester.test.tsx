import { screen, waitFor } from '@testing-library/react'
import { setAccessToken } from '../../lib/api'
import { auth, json, mockApi, renderAt } from '../../testUtils'
import { cls, detail } from './fixtures'
import type { ScheduleItem } from './scheduleApi'
import { addDays, weekStart, ymd } from './scheduleFormat'

// Tester D-181: link nhắc lịch của người dạy /giang-day/lich?lop=&ngay= mở đúng tuần của buổi và lọc đúng lớp.
const now = new Date()
const wk = addDays(weekStart(now), 14) // hai tuần sau, khác tuần hiện tại
const day = addDays(wk, 2)
const at = (h: number) => new Date(day.getFullYear(), day.getMonth(), day.getDate(), h).toISOString()
const item = (o: Partial<ScheduleItem>): ScheduleItem => ({
  id: 1, classId: 3, kind: 'GROUP', studentId: null, mode: 'ONLINE', startsAt: at(9), endsAt: at(10), meetingUrl: 'https://meet.example/abc', taughtBy: 7, taughtByName: 'Cô Hoa',
  status: 'SCHEDULED', marked: false, myStatus: null, note: null, changed: false, previousStartsAt: null, previousEndsAt: null, className: 'Lớp A1', courseTitle: 'IELTS', ...o,
} as ScheduleItem)

beforeEach(() => setAccessToken('t'))
afterEach(() => vi.unstubAllGlobals())

test('link nhắc lịch người dạy: ?ngay= mở tuần chứa buổi, ?lop= lọc lớp', async () => {
  const calls = mockApi({
    '/api/auth/refresh': () => json(200, auth), '/api/me/permissions': () => json(200, { permissions: ['class.teach'], roles: ['TEACHER'] }),
    '/api/teaching/classes': () => json(200, [cls]),
    '/api/classes/3': () => json(200, detail),
    [`/api/me/schedule?from=${ymd(wk)}&to=${ymd(addDays(wk, 6))}`]: () =>
      json(200, [item({ id: 1 }), item({ id: 2, classId: 4, className: 'Lớp B2', startsAt: at(13), endsAt: at(14) })]),
  })
  renderAt(`/giang-day/lich?lop=3&ngay=${ymd(day)}`)
  expect(await screen.findByRole('link', { name: 'Vào lớp Lớp A1' })).toBeInTheDocument() // buổi của tuần ?ngay=
  expect(screen.queryByRole('link', { name: 'Vào lớp Lớp B2' })).not.toBeInTheDocument()
  await waitFor(() => expect(screen.getByLabelText('Lớp')).toHaveValue(String(cls.id)))
  expect(calls.some((c) => c.startsWith(`/api/me/schedule?from=${ymd(weekStart(now))}&`))).toBe(false)
})
