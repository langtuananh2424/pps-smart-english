import { DataTable, FilterBar, PageHeader, Select, Status, useListParams, Pager } from '../../../components/staff'
import { formatBand } from '../../courses/format'
import { percentLevel } from '../../placement/labels'
import { SKILL_LABEL } from '../cms/exams/api'
import { Loading, RetryError } from '../ui'
import { useGradingRows, useSessionOptions, type GradingRow } from './api'
import { NO_NAME } from './cells'
import { vnFull } from './vnTime'
import { sessionTitle } from './sessionCells'

export function GradeState({ row }: { row: { band: number | null; percent?: number | null; holder: GradingRow['holder']; inRoom?: boolean } }) {
  if (row.band != null || row.percent != null) return <Status tone="success">Đã chấm</Status>
  if (row.inRoom) return <Status tone="brand">Đang chờ thi Nói</Status>
  return row.holder ? <Status tone="warning">Đang chấm</Status> : <Status tone="neutral">Chờ chấm</Status>
}

// FR-ADM-06 (D-262): hàng chờ chấm Viết, Nói (placement.grade), mỗi dòng một kỹ năng, tự làm mới.
export function PlacementGradingPage() {
  const f = useListParams({ q: '', sessionId: '', skill: '', status: '' })
  const list = useGradingRows({ sessionId: f.params.sessionId, skill: f.params.skill, status: f.params.status }, f.page)
  const sessions = useSessionOptions()

  return (
    <>
      <PageHeader title="Chấm đầu vào" subtitle="Chưa chấm đứng trước." />
      <FilterBar>
        <Select aria-label="Ca" value={f.params.sessionId} onChange={(e) => f.set('sessionId', e.target.value)} className="w-full sm:w-64">
          <option value="">Ca</option>
          {sessions.data?.map((s) => <option key={s.id} value={s.id}>{sessionTitle(s.id, s.name)}</option>)}
          {sessions.data && f.params.sessionId && !sessions.data.some((s) => String(s.id) === f.params.sessionId) && <option value={f.params.sessionId}>Ca #{f.params.sessionId}</option>}
        </Select>
        <Select aria-label="Kỹ năng" value={f.params.skill} onChange={(e) => f.set('skill', e.target.value)} className="w-full sm:w-44">
          <option value="">Kỹ năng</option>
          <option value="WRITING">Viết</option>
          <option value="SPEAKING">Nói</option>
        </Select>
        <Select aria-label="Trạng thái" value={f.params.status} onChange={(e) => f.set('status', e.target.value)} className="w-full sm:w-44">
          <option value="">Trạng thái</option>
          <option value="WAITING">Chờ chấm</option>
          <option value="CLAIMED">Đang chấm</option>
          <option value="GRADED">Đã chấm</option>
        </Select>
      </FilterBar>

      {list.data ? (
        <DataTable
          caption="Bài chờ chấm"
          rows={list.data.data}
          rowKey={(r) => `${r.attemptId}-${r.skill}`}
          rowHref={(r) => `/quan-tri/dau-vao/cham/${r.attemptId}${r.skill === 'SPEAKING' ? '#noi' : ''}`}
          twoLine
          empty={<p className="font-semibold text-ink-secondary">Không có bài nào.</p>}
          columns={[
            {
              key: 'who',
              header: 'Người làm',
              render: (r) => (
                <span className="flex min-w-0 flex-col leading-tight">
                  <span className="whitespace-normal break-words font-bold text-ink">{r.fullName || NO_NAME}</span>
                  <span className="text-xs font-medium text-ink-secondary">{r.phoneMasked}</span>
                </span>
              ),
            },
            { key: 'skill', header: 'Kỹ năng', render: (r) => SKILL_LABEL[r.skill] ?? r.skill },
            { key: 'session', header: 'Ca', render: (r) => r.sessionId == null ? '—' : sessionTitle(r.sessionId, r.sessionName) },
            { key: 'test', header: 'Đề', render: (r) => r.testTitle },
            { key: 'submitted', header: 'Nộp lúc', render: (r) => vnFull(r.submittedAt) },
            { key: 'holder', header: 'Người chấm', render: (r) => (r.mine ? 'Bạn' : (r.holder?.name ?? '—')) },
            { key: 'score', header: 'Điểm', numeric: true, render: (r) => (r.band != null ? formatBand(r.band) : r.percent != null ? percentLevel(r.percent, r.level) : '—') },
            { key: 'status', header: 'Trạng thái', render: (r) => <GradeState row={r} /> },
          ]}
        />
      ) : list.isError ? (
        <RetryError error={list.error} onRetry={() => list.refetch()} title="Không thể tải bài chấm" />
      ) : (
        <Loading text="Đang tải bài chấm…" />
      )}
      {list.data && list.isError && <p role="alert" className="text-[13px] font-bold text-danger-fg">Chưa làm mới được danh sách.</p>}
      <Pager page={f.page} total={list.data?.total} busy={list.isPlaceholderData} onPage={f.setPage} />
    </>
  )
}
