import { useState } from 'react'
import { Link, useSearchParams } from 'react-router'
import { ButtonLink, DataTable, FilterBar, PageHeader, SearchInput, staffIcon, type Column } from '../../components/staff'
import { useBoard, useClassDetail, type StudentProgress } from './api'
import { base, classPath, LAG_LABEL, num } from './format'
import { Gate, useNum } from './ui'

const rate = (s: StudentProgress) => (s.attendance.ratePercent == null ? '—' : `${s.attendance.ratePercent}%${s.attendance.absent ? ` · vắng ${s.attendance.absent}` : ''}`)

const columns = (classId: number): Column<StudentProgress>[] => [
  {
    key: 'name',
    header: 'Học viên',
    render: (s) => (
      <span className="flex flex-wrap items-center gap-x-2">
        <Link to={classPath(classId, `/hoc-vien/${s.userId}`)} className="font-bold text-ink hover:text-brand-strong">{s.displayName}</Link>
        {s.lagReasons.map((r) => <span key={r} className="text-xs font-bold text-danger-fg">{LAG_LABEL[r] ?? r}</span>)}
      </span>
    ),
  },
  { key: 'lesson', header: 'Bài giảng', numeric: true, render: (s) => `${s.lessonPercent}%` },
  { key: 'unit', header: 'Unit', render: (s) => `${s.currentTopicTitle ?? 'Đã xong'} (${Math.min(s.unitIndex, s.totalUnits)}/${s.totalUnits})` },
  {
    key: 'asg',
    header: 'Bài giao',
    render: (s) => {
      const a = s.assignments
      return `${a.submitted} nộp · ${a.late} trễ · ${a.overdue} quá hạn · ${a.pending} chưa${(a.notPassed ?? 0) > 0 ? ` · ${a.notPassed} chưa đạt` : ''}`
    },
  },
  { key: 'avg', header: 'Điểm TB', numeric: true, render: (s) => (s.avgPercent == null ? '—' : `${s.avgPercent}%`) },
  { key: 'tests', header: 'Kiểm tra chương', render: (s) => (s.chapterTests.length ? s.chapterTests.map((t) => num(t.percent) + (t.percent == null ? '' : '%')).join(', ') : '—') },
  { key: 'att', header: 'Chuyên cần', render: rate },
]

// Nút chuyển bộ lọc: vẫn là toggle (aria-pressed), chỉ đổi giao diện.
const tab = (on: boolean) =>
  `inline-flex min-h-11 items-center rounded-[8px] border px-3.5 text-[13px] font-bold md:min-h-9 ${on ? 'border-brand bg-subtle text-ink' : 'border-line bg-surface text-ink-secondary'}`

// #62, FR-CLS-05: bảng tiến độ lớp, lọc tụt lại và tìm theo tên ở phía client (một lớp tối đa vài chục học viên).
export function ProgressPage() {
  const classId = useNum('classId')
  const board = useBoard(classId)
  const detail = useClassDetail(classId)
  // Bộ lọc nằm trên URL (?loc=tut-lai) để link "cần hỗ trợ" ở danh sách lớp mở đúng bộ lọc.
  const [params, setParams] = useSearchParams()
  const lagOnly = params.get('loc') === 'tut-lai'
  const setLagOnly = (on: boolean) => setParams((p) => { on ? p.set('loc', 'tut-lai') : p.delete('loc'); return p }, { replace: true })
  const [name, setName] = useState('')
  const name0 = detail.data?.info.name
  return (
    <>
      <PageHeader
        title="Tiến độ lớp"
        subtitle={name0 ?? 'Bài giảng, bài giao, kiểm tra chương và chuyên cần'}
        breadcrumb={[{ label: 'Lớp của tôi', to: base }, { label: name0 ?? 'Lớp' }]}
        actions={
          <>
            <ButtonLink to={`${base}/lich?lop=${classId}`}>Lịch của lớp</ButtonLink>
            <ButtonLink to={classPath(classId, '/bai-giao')}>Bài đã giao của lớp</ButtonLink>
            <ButtonLink to={classPath(classId, '/mo-unit')}>Mở sớm Unit</ButtonLink>
            <ButtonLink to={classPath(classId, '/giao-bai')} variant="primary" icon={staffIcon.plus}>Giao bài</ButtonLink>
          </>
        }
      />
      <FilterBar
        actions={
          <div className="flex flex-wrap gap-2" role="group" aria-label="Bộ lọc">
            <button type="button" aria-pressed={!lagOnly} onClick={() => setLagOnly(false)} className={tab(!lagOnly)}>Tất cả học viên</button>
            <button type="button" aria-pressed={lagOnly} onClick={() => setLagOnly(true)} className={tab(lagOnly)}>Chỉ học viên tụt lại</button>
          </div>
        }
      >
        <SearchInput aria-label="Tên học viên" value={name} onChange={(e) => setName(e.target.value)} placeholder="Tìm học viên" className="w-full sm:w-[260px]" />
      </FilterBar>
      <Gate q={board}>
        {(b) => {
          const kw = name.trim().toLowerCase()
          const rows = b.students.filter((s) => (!lagOnly || s.lagging) && s.displayName.toLowerCase().includes(kw))
          return (
            <DataTable
              caption="Tiến độ học viên"
              columns={columns(classId)}
              rows={rows}
              rowKey={(s) => s.userId}
              empty={<p className="font-semibold text-ink-secondary">Không có học viên phù hợp.</p>}
            />
          )
        }}
      </Gate>
    </>
  )
}
