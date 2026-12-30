import { inSkillOrder, percentLevel } from '../../placement/labels'
import { Link, useParams } from 'react-router'
import { Card, DataTable, KeyValue, PageHeader, Status } from '../../../components/staff'
import { ApiError } from '../../../lib/api'
import { percent } from '../../exercises/format'
import { formatBand } from '../../courses/format'
import { formatScore } from '../../practice/ResultView'
import { useMyPermissions } from '../api'
import { SKILL_LABEL } from '../cms/exams/api'
import { Loading, RetryError } from '../ui'
import { usePlacementDetail } from './api'
import { AttemptStatus, NO_NAME, scoreText } from './cells'
import { vnFull } from './vnTime'
import { sessionTitle } from './sessionCells'

const LIST_CRUMB = { label: 'Kết quả đầu vào', to: '/quan-tri/dau-vao/ket-qua' }
const STEP_STATE = {
  DONE: { label: 'Xong', tone: 'success' },
  CURRENT: { label: 'Đang làm', tone: 'warning' },
  TODO: { label: 'Chưa làm', tone: 'neutral' },
} as const

// FR-ADM-06 (D-262): chi tiết một lượt, hiện đủ số điện thoại; không có câu trả lời.
export function PlacementResultDetailPage() {
  const { id = '' } = useParams()
  const q = usePlacementDetail(id)
  const r = q.data
  const canManage = useMyPermissions().data?.has('cms.manage')

  if (q.isPending) return <Loading text="Đang tải kết quả…" />
  if (q.error instanceof ApiError && q.error.status === 404) {
    return (
      <>
        <PageHeader title="Kết quả đầu vào" breadcrumb={[LIST_CRUMB]} />
        <p role="alert" className="font-bold text-ink-secondary">Không tìm thấy lượt làm.</p>
      </>
    )
  }
  if (q.isError || !r) return <RetryError error={q.error} onRetry={() => q.refetch()} title="Không thể tải kết quả" />
  const name = r.fullName || NO_NAME

  return (
    <>
      <PageHeader
        breadcrumb={[LIST_CRUMB, { label: name }]}
        title={name}
        status={<AttemptStatus status={r.status} />}
      />
      <Card title="Thông tin">
        <KeyValue
          items={[
            { label: 'Số điện thoại', value: r.phone ? <a href={`tel:${r.phone}`} className="text-brand-strong underline">{r.phone}</a> : '—' },
            { label: 'Đối tượng', value: r.guest ? 'Khách' : 'Học viên' },
            { label: 'Đề', value: `${r.testTitle} (${r.kind})` },
            { label: 'Bắt đầu', value: vnFull(r.startedAt) },
            { label: 'Nộp lúc', value: vnFull(r.submittedAt) },
            { label: 'Kết quả chung', value: r.partial ? 'Chỉ làm một số kỹ năng' : scoreText(r.overallBand, r.overallLevel) },
            ...(r.session
              ? [{
                  label: 'Ca',
                  value: canManage ? (
                    <Link to={`/quan-tri/dau-vao/ca-thi/${r.session.id}`} className="break-words text-brand-strong underline">{sessionTitle(r.session.id, r.session.name)}</Link>
                  ) : (
                    <span className="break-words">{sessionTitle(r.session.id, r.session.name)}</span>
                  ),
                }]
              : []),
            ...(r.pendingSkills?.length ? [{ label: 'Chờ điểm', value: r.pendingSkills.map((k) => SKILL_LABEL[k] ?? k).join(', ') }] : []),
            ...(r.examCode ? [{ label: 'Mã dự thi', value: <span className="font-mono tracking-wider">{r.examCode}</span> }] : []),
          ]}
        />
      </Card>
      {r.status === 'IN_PROGRESS' && !!r.steps?.length && (
        <Card title="Tiến độ" flush>
          <DataTable
            bare
            caption="Tiến độ từng phần"
            rows={r.steps}
            rowKey={(p) => p.skill}
            columns={[
              { key: 'skill', header: 'Phần', render: (p) => <span className="font-bold">{SKILL_LABEL[p.skill] ?? p.skill}</span> },
              { key: 'state', header: 'Trạng thái', render: (p) => <Status tone={STEP_STATE[p.status].tone}>{STEP_STATE[p.status].label}</Status> },
            ]}
          />
        </Card>
      )}
      <Card title="Từng kỹ năng" flush>
        <DataTable
          bare
          caption="Kết quả từng kỹ năng"
          rows={inSkillOrder(r.skills)}
          rowKey={([skill]) => skill}
          empty={<p className="px-4 py-3 font-semibold text-ink-secondary">Chưa có kết quả.</p>}
          columns={[
            { key: 'skill', header: 'Kỹ năng', render: ([skill]) => <span className="font-bold">{SKILL_LABEL[skill] ?? skill}</span> },
            { key: 'correct', header: 'Đúng', numeric: true, render: ([, s]) => `${formatScore(s.correct)}/${s.total}` },
            { key: 'percent', header: 'Tỉ lệ', numeric: true, render: ([, s]) => percent(s.percent) },
            { key: 'score', header: 'Band / trình độ', numeric: true, render: ([, s]) => scoreText(s.band, s.level) },
          ]}
        />
      </Card>
      {inSkillOrder(r.manualSkills).map(([skill, m]) => (
        <Card key={skill} title={`Điểm ${SKILL_LABEL[skill] ?? skill}`}>
          <p className="text-[15px] font-bold text-ink">{m.band != null ? `Band ${formatBand(m.band)}` : m.percent != null ? percentLevel(m.percent, m.level) : 'Chưa có điểm.'}</p>
          {m?.comment && <p className="mt-2 whitespace-pre-wrap break-words text-[14px] text-ink">{m.comment}</p>}
        </Card>
      ))}
    </>
  )
}
