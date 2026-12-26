import { useState } from 'react'
import { ApiError } from '../../lib/api'
import { fmtTime } from '../teaching/format'
import { validateRange } from './ExportCsvDialog'
import { Button, Card, DataTable, Field, FilterBar, PageHeader, Select, staffIcon } from '../../components/staff'
import { Loading, RetryError } from './ui'
import { exportTeachingCsv, useRefreshReport, useReportClasses, useTeachingReport, type ReportFilters } from './teachingReportApi'

const ROLE_LABEL = { TEACHER: 'Giáo viên', ASSISTANT: 'Trợ giảng' } as const
const iso = (d: Date) => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
const monthRange = () => {
  const now = new Date()
  return { from: iso(new Date(now.getFullYear(), now.getMonth(), 1)), to: iso(now) }
}
const nf = new Intl.NumberFormat('vi-VN', { maximumFractionDigits: 2 })
const hours = (h: number) => `${nf.format(h)} giờ`

// FR-CLS-05, D-176: báo cáo buổi dạy đã điểm danh, không tính lương.
export function TeachingReportPage() {
  const [f, setF] = useState<ReportFilters>({ ...monthRange(), role: '', classId: '' })
  const [busy, setBusy] = useState(false)
  const [failure, setFailure] = useState<string | null>(null)
  const range = validateRange(f.from, f.to)
  const valid = !range.from && !range.to
  const q = useTeachingReport(f, valid)
  const classes = useReportClasses()
  const refresh = useRefreshReport()
  const set = (k: keyof ReportFilters) => (e: { target: { value: string } }) => setF((s) => ({ ...s, [k]: e.target.value }))

  async function exportFile() {
    setBusy(true)
    setFailure(null)
    try {
      const { blob, filename } = await exportTeachingCsv(f)
      const url = URL.createObjectURL(blob)
      const a = document.createElement('a')
      a.href = url
      a.download = filename
      a.click()
      URL.revokeObjectURL(url)
      await refresh()
    } catch (err) {
      setFailure(err instanceof ApiError ? (err.status === 403 ? 'Bạn không có quyền xuất báo cáo.' : err.message) : 'Không thể xuất file. Kiểm tra kết nối rồi thử lại.')
    } finally {
      setBusy(false)
    }
  }

  const err = (m?: string) => m && <p role="alert" className="text-xs font-bold text-danger-fg">{m}</p>
  const r = q.data

  return (
    <>
      <PageHeader title="Báo cáo số buổi dạy" subtitle="Chỉ tính các buổi đã điểm danh. Hệ thống không tính lương." />
      <FilterBar
        actions={
          <Button variant="primary" icon={staffIcon.download} onClick={exportFile} disabled={busy || !valid || q.isPending || q.isError}>
            {busy ? 'Đang xuất…' : 'Xuất file'}
          </Button>
        }
      >
        <Field icon={staffIcon.calendar} type="date" aria-label="Từ ngày" value={f.from} onChange={set('from')} aria-invalid={!!range.from} className="w-full sm:w-44" />
        <Field icon={staffIcon.calendar} type="date" aria-label="Đến ngày" value={f.to} onChange={set('to')} aria-invalid={!!range.to} className="w-full sm:w-44" />
        <Select aria-label="Vai trò" value={f.role} onChange={set('role')} className="w-full sm:w-40">
          <option value="">Vai trò</option>
          <option value="TEACHER">Giáo viên</option>
          <option value="ASSISTANT">Trợ giảng</option>
        </Select>
        <Select aria-label="Lớp" value={f.classId} onChange={set('classId')} className="w-full sm:w-56">
          <option value="">Lớp</option>
          {classes.data?.map((c) => (
            <option key={c.id} value={c.id}>{c.name} · {c.courseTitle}</option>
          ))}
        </Select>
      </FilterBar>
      {err(range.from)}
      {err(range.to)}
      {failure && <p role="alert" className="font-bold text-danger-fg">{failure}</p>}

      {!valid ? null : q.isPending ? (
        <Loading />
      ) : q.isError ? (
        <RetryError error={q.error} onRetry={() => q.refetch()} />
      ) : (
        <>
          <DataTable
            caption="Tổng hợp theo người dạy"
            rows={r!.teachers}
            rowKey={(t) => `${t.userId}-${t.role}`}
            empty={<p className="font-semibold text-ink-secondary">Không có buổi dạy nào đã điểm danh trong khoảng này.</p>}
            columns={[
              { key: 'name', header: 'Người dạy', render: (t) => <span className="font-bold">{t.displayName}</span> },
              { key: 'role', header: 'Vai trò', render: (t) => ROLE_LABEL[t.role] ?? t.role },
              { key: 'group', header: 'Buổi nhóm', numeric: true, render: (t) => t.groupSessions },
              { key: 'tutoring', header: 'Buổi kèm 1-1', numeric: true, render: (t) => t.tutoringSessions },
              { key: 'hours', header: 'Tổng giờ', numeric: true, render: (t) => hours(t.totalHours) },
            ]}
          />

          {r!.editedSessions.length > 0 && (
            <section aria-label="Buổi bị sửa điểm danh">
              <Card title="Buổi bị sửa điểm danh sau lần xuất trước">
                <p className="mb-3 text-[13px] text-ink-secondary">Lần xuất trước: {r!.lastExportAt ? fmtTime(r!.lastExportAt) : 'Chưa từng xuất'}</p>
                <ul className="flex flex-col gap-2">
                  {r!.editedSessions.map((s) => (
                    <li key={s.sessionId} className="rounded-[8px] bg-muted p-3 text-[13px] text-ink">
                      <span className="font-bold">{s.className}</span> · {s.teacherName} · {fmtTime(s.startsAt)}
                      <span className="block text-xs text-ink-secondary">Sửa {s.edits} lần, lần cuối {fmtTime(s.lastEditedAt)}</span>
                    </li>
                  ))}
                </ul>
              </Card>
            </section>
          )}
        </>
      )}
    </>
  )
}
