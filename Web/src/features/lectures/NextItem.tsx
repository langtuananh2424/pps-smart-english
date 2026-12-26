import { Link } from 'react-router'
import type { SectionItem } from '../home/types'
import { btnPrimary } from './ui'

export const nextLabel = (next: SectionItem | null) => (!next ? 'Hoàn tất chủ đề →' : next.kind === 'BANK' ? 'Làm bài tập tiếp theo →' : next.kind === 'FLASHCARD' ? 'Học thẻ từ →' : 'Bài tiếp theo →')

// Nút sang mục kế tiếp của unit; không còn mục thì về danh sách bài.
export function NextItemButton({ next, go, listHref, className = '' }: { next: SectionItem | null; go: (item: SectionItem) => void; listHref: string; className?: string }) {
  const cls = `${btnPrimary} min-h-11 rounded-xl text-sm ${className}`
  return next ? (
    <button type="button" onClick={() => go(next)} className={cls}>
      {nextLabel(next)}
    </button>
  ) : (
    <Link to={listHref} className={cls}>
      {nextLabel(null)}
    </Link>
  )
}
