import { Link } from 'react-router'
import { RowMenu, Status, staffIcon, type RowMenuItem } from '../../../../components/staff'
import { fmtUpdated, type BankSearchItem } from './bankSearch'

export type QuickFilter = 'ALL' | 'PRACTICE' | 'TRIAL' | 'DRAFT'

export const QUICK_FILTERS: { key: QuickFilter; label: string }[] = [
  { key: 'ALL', label: 'Tất cả' },
  { key: 'PRACTICE', label: 'Luyện tập' },
  { key: 'TRIAL', label: 'Học thử' },
  { key: 'DRAFT', label: 'Nháp' },
]

// Lọc nhanh chạy trên máy chủ để tổng số và số trang đúng với bộ lọc.
export const filterParams = (f: string) => ({
  mode: f === 'PRACTICE' ? 'PRACTICE' : '',
  trial: f === 'TRIAL' ? 'true' : '',
  status: f === 'DRAFT' ? 'DRAFT' : '',
})

const MODE = { PRACTICE: 'Luyện tập', EXAM: 'Thi' }

interface Props {
  banks: BankSearchItem[]
  // Hiện đường dẫn "Khóa › Chủ đề" (khi không đang xem một chủ đề cụ thể).
  showPath: boolean
  menu: (b: BankSearchItem) => RowMenuItem[]
}

// Thẻ hai dòng: tên bộ (mở trang soạn) và dòng phụ số câu, chế độ, học thử, trạng thái, sửa lần cuối.
export function BankCards({ banks, showPath, menu }: Props) {
  return (
    <ul aria-label="Bộ câu hỏi" className="flex flex-col gap-2">
      {banks.map((b) => (
        <li key={b.id} className="flex items-center gap-2 rounded-[12px] border border-line bg-surface px-4 py-3">
          <div className="flex min-w-0 flex-1 flex-col gap-1">
            <Link to={`/quan-tri/cms/ngan-hang/${b.id}`} className="inline-flex min-h-12 items-center text-[15px] font-bold text-ink hover:text-brand-strong md:min-h-0">
              {b.title}
            </Link>
            {showPath && <span className="text-[13px] text-ink-secondary">{b.courseTitle} › {b.topicTitle}</span>}
            <span className="flex flex-wrap items-center gap-x-2 gap-y-1 text-[13px] text-ink-secondary">
              <span>{b.questionCount} câu</span>
              <span>· {MODE[b.mode]}</span>
              {b.isTrial && <span>· Học thử</span>}
              <span>·</span>
              <Status tone={b.status === 'PUBLISHED' ? 'success' : 'neutral'}>{b.status === 'PUBLISHED' ? 'Xuất bản' : 'Nháp'}</Status>
              <span>· Sửa {fmtUpdated(b.updatedAt)}</span>
            </span>
          </div>
          <RowMenu label={`Thao tác bộ ${b.title}`} items={menu(b)} />
        </li>
      ))}
    </ul>
  )
}

export const bankMenuItems = (
  b: BankSearchItem,
  a: { edit: () => void; toggle: () => void; remove: () => void; toggling: boolean; removing: boolean },
): RowMenuItem[] => [
  { label: 'Thuộc tính', icon: staffIcon.settings, onSelect: a.edit },
  { label: b.status === 'PUBLISHED' ? 'Ngừng xuất bản' : 'Xuất bản', icon: b.status === 'PUBLISHED' ? staffIcon.unpublish : staffIcon.check, disabled: a.toggling, onSelect: () => !a.toggling && a.toggle() },
  { label: 'Xóa', icon: staffIcon.delete, danger: true, disabled: a.removing, onSelect: () => !a.removing && a.remove() },
]
