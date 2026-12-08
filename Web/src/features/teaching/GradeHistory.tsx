import { DataTable, type Column } from '../../components/staff'
import type { AsgProgressRow, GradeEntry, StaffMember } from './api'
import { fmtTime, score } from './format'

interface Line {
  key: string
  version: string
  score: string
  comment: string
  by: string
}

// Lịch sử chỉnh: phiên bản mới nhất là "Bản hiện tại", dòng cuối là kết quả ban đầu của Cam.
export function GradeHistory({ grades, staff, row }: { grades: GradeEntry[]; staff: StaffMember[]; row?: AsgProgressRow }) {
  const sorted = [...grades].sort((a, b) => b.gradedAt.localeCompare(a.gradedAt))
  const who = (id: number) => staff.find((s) => s.userId === id)?.displayName ?? `Người dùng #${id}`
  const lines: Line[] = [
    ...sorted.map((g, i) => ({ key: String(g.id), version: i === 0 ? 'Bản hiện tại' : `Bản ${sorted.length - i}`, score: score(g.score, row?.maxScore ?? null), comment: g.comment ?? '—', by: `${who(g.gradedBy)} · ${fmtTime(g.gradedAt)}` })),
    { key: 'cam', version: 'Điểm Cam chấm · Kết quả ban đầu', score: score(row?.aiScore ?? null, row?.maxScore ?? null), comment: '—', by: 'Cam' },
  ]
  const columns: Column<Line>[] = [
    { key: 'version', header: 'Phiên bản', render: (l) => l.version },
    { key: 'score', header: 'Điểm', numeric: true, render: (l) => l.score },
    { key: 'comment', header: 'Nhận xét', render: (l) => l.comment },
    { key: 'by', header: 'Người cập nhật', render: (l) => l.by },
  ]
  return (
    <section>
      <h2 className="mb-2 text-[14px] font-bold text-ink">Lịch sử chỉnh</h2>
      <DataTable caption="Lịch sử chỉnh điểm" columns={columns} rows={lines} rowKey={(l) => l.key} />
    </section>
  )
}
