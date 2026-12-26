import type { ReactNode } from 'react'
import { DataTable, Status, type Column, type StatusTone } from '../../../components/staff'
import type { RowResult, StudentRow } from './api'

// Ngày ISO (YYYY-MM-DD) hiện dạng dd/mm/yyyy, không qua Date để khỏi lệch múi giờ.
export const fmtIso = (iso: string | null | undefined) => {
  const m = iso ? /^(\d{4})-(\d{2})-(\d{2})$/.exec(iso) : null
  return m ? `${m[3]}/${m[2]}/${m[1]}` : iso || '—'
}

const STATUS: Record<RowResult['status'], [string, StatusTone]> = {
  NEW: ['Tạo tài khoản mới', 'brand'],
  EXISTING: ['Đã có tài khoản', 'success'],
  UNCHANGED: ['Không thay đổi', 'neutral'],
  ERROR: ['Lỗi', 'danger'],
}
const ACCESS: Record<string, string> = { CREATED: 'Cấp khóa', EXTENDED: 'Gia hạn khóa', UNCHANGED: 'Giữ hạn hiện tại' }
const PLACEMENT: Record<string, string> = { PLACE: 'Xếp vào lớp', ALREADY: 'Đã ở lớp này' }
const CREDENTIAL: Record<string, string> = { INVITE: 'Gửi email mời', TEMP_PASSWORD: 'Cấp mật khẩu tạm' }

// Việc sẽ làm (hoặc đã làm) với một dòng, gộp thành một câu ngắn.
export function rowActions(r: RowResult) {
  if (r.status === 'ERROR') return ''
  return [r.access && ACCESS[r.access], r.placement && PLACEMENT[r.placement], r.credential && CREDENTIAL[r.credential]].filter(Boolean).join(' · ')
}

interface Props {
  rows: StudentRow[]
  results?: Map<number, RowResult> // theo số dòng; có khi danh sách đã được kiểm và chưa đổi
  onRemove?: (row: number) => void
  empty: ReactNode
}

export function RowsTable({ rows, results, onRemove, empty }: Props) {
  const columns: Column<StudentRow>[] = [
    { key: 'row', header: 'Dòng', width: 'w-16', render: (r) => r.row },
    {
      key: 'student',
      header: 'Học viên',
      render: (r) => (
        <span className="min-w-0 text-right md:text-left">
          <span className="block font-bold">{r.fullName || results?.get(r.row)?.fullName || 'Chưa có họ tên'}</span>
          <span className="block break-all text-xs font-normal text-ink-secondary">
            {r.username || 'Chưa có tên đăng nhập'}{r.email ? ` · ${r.email}` : ''}
          </span>
        </span>
      ),
    },
    { key: 'dob', header: 'Ngày sinh', width: 'w-28', render: (r) => fmtIso(r.dateOfBirth) },
  ]
  if (results)
    columns.push({
      key: 'status',
      header: 'Kết quả kiểm tra',
      render: (r) => {
        const res = results.get(r.row)
        if (!res) return '—'
        const [label, tone] = STATUS[res.status]
        return (
          <span className="flex min-w-0 flex-col items-end gap-0.5 md:items-start">
            <Status tone={tone}>{label}</Status>
            <span className={`text-xs ${res.error ? 'font-bold text-danger-fg' : 'text-ink-secondary'}`}>{res.error ?? rowActions(res)}</span>
          </span>
        )
      },
    })
  if (onRemove)
    columns.push({
      key: 'remove',
      header: 'Thao tác',
      width: 'w-24',
      render: (r) => (
        <button
          type="button"
          onClick={() => onRemove(r.row)}
          aria-label={`Bỏ dòng ${r.row}`}
          className="min-h-11 text-[13px] font-bold text-danger-fg hover:underline md:min-h-8"
        >
          Bỏ
        </button>
      ),
    })
  return <DataTable caption="Danh sách học viên" rows={rows} rowKey={(r) => r.row} columns={columns} twoLine empty={empty} />
}
