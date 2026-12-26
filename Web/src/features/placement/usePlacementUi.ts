import { useState } from 'react'
import { parseMarkMap, type Marks } from '../practice/marks'
import { uiKey } from './store'

export interface PlacementUi {
  partKey: string | null
  flags: number[]
  introSeen: string[]
  marks: Record<string, Marks> // đánh dấu bài đọc theo nhóm câu
}

const EMPTY: PlacementUi = { partKey: null, flags: [], introSeen: [], marks: {} }

function load(id: number | string): PlacementUi {
  try {
    const v = JSON.parse(localStorage.getItem(uiKey(id)) ?? 'null') as Partial<PlacementUi> | null
    return {
      partKey: typeof v?.partKey === 'string' ? v.partKey : null,
      flags: Array.isArray(v?.flags) ? v.flags.filter((x) => typeof x === 'number') : [],
      introSeen: Array.isArray(v?.introSeen) ? v.introSeen.filter((x) => typeof x === 'string') : [],
      marks: parseMarkMap(v?.marks),
    }
  } catch {
    return EMPTY
  }
}

// Trạng thái chỉ ở trên máy (Part đang mở, câu và chữ đã đánh dấu, kỹ năng đã giới thiệu). Chỉ ghi khi người dùng thao tác,
// để sau khi nộp không có effect nào ghi lại khóa vừa xóa.
export function usePlacementUi(attemptId: number | string) {
  const [ui, setUi] = useState(() => load(attemptId))
  const update = (patch: (u: PlacementUi) => Partial<PlacementUi>) =>
    setUi((u) => {
      const next = { ...u, ...patch(u) }
      try {
        localStorage.setItem(uiKey(attemptId), JSON.stringify(next))
      } catch { /* không lưu được */ }
      return next
    })
  return { ui, update }
}
