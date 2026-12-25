import { createContext, useContext, type ReactNode } from 'react'
import { useNavigate, useSearchParams } from 'react-router'
import { useRoadmap } from '../home/api'
import { NextItemButton } from './NextItem'
import { itemHref, nextItem, unitItems } from './unitItems'

// Nút sang mục kế tiếp của unit, do màn chứa bài tập cấp; các màn kết quả đặt nó cạnh "Làm lại" nên chỉ hiện khi đã có kết quả.
export const UnitNextContext = createContext<ReactNode>(null)
export const UnitNextSlot = () => useContext(UnitNextContext)

export const unitQuery = (courseId: number | string, topicId: number | string) => `?khoa=${courseId}&unit=${topicId}`

// Màn bài tập, thẻ từ mở riêng kèm ?khoa&unit (bộ IELTS, unit không có bài giảng): lấy mục kế tiếp từ lộ trình. Thiếu hoặc sai tham số thì null.
export function useUnitNext(id: number, kind: 'BANK' | 'FLASHCARD' = 'BANK'): ReactNode {
  const navigate = useNavigate()
  const params = useSearchParams()[0]
  const courseId = Number(params.get('khoa'))
  const topicId = Number(params.get('unit'))
  const valid = Number.isInteger(courseId) && courseId > 0 && Number.isInteger(topicId) && topicId > 0
  const topic = useRoadmap(valid ? courseId : undefined).data?.levels.flatMap((l) => l.topics).find((t) => t.id === topicId)
  if (!valid || !topic) return null
  const items = unitItems(topic)
  if (!items.some((i) => i.kind === kind && i.id === id)) return null
  return (
    <NextItemButton next={nextItem(items, { kind, id })} go={(it) => navigate(itemHref(topic, it, courseId, topicId))} listHref={`/bai-giang/khoa/${courseId}`} className="w-full px-5 md:w-auto" />
  )
}
