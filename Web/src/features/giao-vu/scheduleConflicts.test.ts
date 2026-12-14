import type { ScheduleItem } from './api'
import { teacherConflicts, teachersOf } from './scheduleConflicts'

const item = (id: number, teacher: number | null, start: string, end: string, o: Partial<ScheduleItem> = {}): ScheduleItem => ({
  id, classId: id, className: `Lớp ${id}`, courseTitle: 'K', kind: 'GROUP', mode: 'ONLINE', startsAt: `2026-12-14T${start}:00Z`,
  endsAt: `2026-12-14T${end}:00Z`, meetingUrl: null, taughtBy: teacher, taughtByName: teacher ? `GV ${teacher}` : null,
  status: 'SCHEDULED', marked: false, ...o,
})

describe('buổi trùng giờ cùng giáo viên', () => {
  test('chồng giờ thì đánh dấu cả hai; nối tiếp sát nhau thì không', () => {
    const got = teacherConflicts([item(1, 7, '09:00', '10:00'), item(2, 7, '09:30', '10:30'), item(3, 7, '10:30', '11:30')])
    expect([...got].sort()).toEqual([1, 2])
  })

  test('khác giáo viên, chưa có giáo viên hoặc buổi đã hủy thì không tính', () => {
    expect(teacherConflicts([item(1, 7, '09:00', '10:00'), item(2, 8, '09:00', '10:00')]).size).toBe(0)
    expect(teacherConflicts([item(1, null, '09:00', '10:00'), item(2, null, '09:00', '10:00')]).size).toBe(0)
    expect(teacherConflicts([item(1, 7, '09:00', '10:00'), item(2, 7, '09:00', '10:00', { status: 'CANCELLED' })]).size).toBe(0)
  })

  test('buổi dài bao trùm hai buổi ngắn: cả ba đều trùng', () => {
    const got = teacherConflicts([item(1, 7, '08:00', '12:00'), item(2, 7, '09:00', '10:00'), item(3, 7, '10:30', '11:00')])
    expect([...got].sort()).toEqual([1, 2, 3])
  })

  test('danh sách giáo viên không lặp, xếp theo tên', () => {
    expect(teachersOf([item(1, 8, '09:00', '10:00'), item(2, 7, '09:00', '10:00'), item(3, 8, '11:00', '12:00')])).toEqual([
      { id: 7, name: 'GV 7' },
      { id: 8, name: 'GV 8' },
    ])
  })
})
