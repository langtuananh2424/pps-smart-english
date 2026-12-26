import { Button } from '../../../components/staff'
import { useDeletePreview, type DeleteKind, type DeletePreview } from './api'

const PARTS = [['levels', 'cấp độ'], ['topics', 'chủ đề'], ['lessons', 'bài giảng'], ['banks', 'bộ câu hỏi'], ['questions', 'câu hỏi'], ['flashcardSets', 'bộ thẻ']] as const
const SELF: Partial<Record<DeleteKind, keyof DeletePreview['counts']>> = { levels: 'levels', topics: 'topics', lessons: 'lessons', banks: 'banks', 'flashcard-sets': 'flashcardSets' }

// "Xóa luôn 2 bài giảng, 1 bộ câu hỏi, 12 câu hỏi." Số của chính mục đang xóa không tính vào.
export function insideText(kind: DeleteKind, c: DeletePreview['counts']) {
  const parts = PARTS.map(([k, label]) => [(c[k] ?? 0) - (SELF[kind] === k ? 1 : 0), label] as const).filter(([n]) => n > 0)
  return parts.length ? `Xóa luôn ${parts.map(([n, label]) => `${n} ${label}`).join(', ')}.` : ''
}

// Xác nhận xóa hai bước, có xem trước. Đang tải thì khóa nút để người xóa thấy số sẽ mất; lỗi xem trước vẫn cho xóa vì server tự chặn.
export function DeleteConfirm({ kind, id, title, published, pending, onConfirm, onCancel, className }: {
  kind: DeleteKind
  id: number
  title: string
  /** Chỉ gợi ý ngừng xuất bản khi mục đang xuất bản. */
  published?: boolean
  pending?: boolean
  onConfirm: () => void
  onCancel: () => void
  className?: string
}) {
  const { data, isPending: checking } = useDeletePreview(kind, id)
  const blocked = (data?.blockers.length ?? 0) > 0
  return (
    <div className={`flex flex-wrap items-center gap-2 bg-page ${className ?? ''}`}>
      <span className="text-[13px] font-bold text-ink">Xóa {title}?</span>
      {checking && <span className="text-[13px] text-ink-secondary">Đang kiểm tra...</span>}
      {data && !blocked && <span className="text-[13px] text-ink-secondary">{insideText(kind, data.counts)}</span>}
      {blocked && (
        <span role="alert" className="text-[13px] font-bold text-danger-fg">
          Không xóa được: đã có {data!.blockers.join(', ')}.{published && ' Hãy ngừng xuất bản thay vì xóa.'}
        </span>
      )}
      <Button variant="danger" disabled={pending || blocked || checking} onClick={onConfirm}>
        Xác nhận xóa
      </Button>
      <Button variant="ghost" onClick={onCancel}>
        Hủy
      </Button>
    </div>
  )
}
