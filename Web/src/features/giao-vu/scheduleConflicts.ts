import type { ScheduleItem } from './api'

// Buổi trùng giờ của cùng một giáo viên (buổi đã hủy không tính). Trả mã các buổi bị trùng.
// Chỉ so trong những buổi đã tải, nên khi lọc theo khóa/lớp thì có thể bỏ sót trùng với lớp ngoài bộ lọc.
export function teacherConflicts(items: ScheduleItem[]): Set<number> {
  const out = new Set<number>()
  const live = items.filter((s) => s.taughtBy != null && s.status !== 'CANCELLED')
  const byTeacher = new Map<number, ScheduleItem[]>()
  for (const s of live) byTeacher.set(s.taughtBy!, [...(byTeacher.get(s.taughtBy!) ?? []), s])
  for (const list of byTeacher.values()) {
    const sorted = [...list].sort((a, b) => Date.parse(a.startsAt) - Date.parse(b.startsAt))
    let latestEnd = -Infinity
    let latestId = -1
    for (const s of sorted) {
      const start = Date.parse(s.startsAt)
      if (start < latestEnd) {
        out.add(s.id)
        out.add(latestId)
      }
      const end = Date.parse(s.endsAt)
      if (end > latestEnd) {
        latestEnd = end
        latestId = s.id
      }
    }
  }
  return out
}

// Giáo viên có buổi trong tuần, theo tên, để chọn ở bộ lọc.
export function teachersOf(items: ScheduleItem[]) {
  const m = new Map<number, string>()
  for (const s of items) if (s.taughtBy != null) m.set(s.taughtBy, s.taughtByName ?? `Giáo viên ${s.taughtBy}`)
  return [...m].map(([id, name]) => ({ id, name })).sort((a, b) => a.name.localeCompare(b.name, 'vi'))
}
