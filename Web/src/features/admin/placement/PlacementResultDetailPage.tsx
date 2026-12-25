import { useParams } from 'react-router'
import { Card, DataTable, KeyValue, PageHeader } from '../../../components/staff'
import { ApiError } from '../../../lib/api'
import { percent } from '../../exercises/format'
import { SKILL_LABEL } from '../../placement/labels'
import { formatScore } from '../../practice/ResultView'
import { fmtTime, Loading, RetryError } from '../ui'
import { usePlacementDetail } from './api'
import { AttemptStatus, NO_NAME, scoreText } from './cells'

const LIST_CRUMB = { label: 'Kết quả đầu vào', to: '/quan-tri/dau-vao/ket-qua' }

// FR-ADM-06 (D-262): chi tiết một lượt, hiện đủ số điện thoại; không có câu trả lời.
export function PlacementResultDetailPage() {
  const { id = '' } = useParams()
  const q = usePlacementDetail(id)
  const r = q.data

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
      <PageHeader breadcrumb={[LIST_CRUMB, { label: name }]} title={name} status={<AttemptStatus status={r.status} />} />
      <Card title="Thông tin">
        <KeyValue
          items={[
            { label: 'Số điện thoại', value: r.phone ? <a href={`tel:${r.phone}`} className="text-brand-strong underline">{r.phone}</a> : '—' },
            { label: 'Đối tượng', value: r.guest ? 'Khách' : 'Học viên' },
            { label: 'Đề', value: `${r.testTitle} (${r.kind})` },
            { label: 'Bắt đầu', value: fmtTime(r.startedAt) },
            { label: 'Nộp lúc', value: fmtTime(r.submittedAt) },
            { label: 'Kết quả chung', value: scoreText(r.overallBand, r.overallLevel) },
          ]}
        />
      </Card>
      <Card title="Từng kỹ năng" flush>
        <DataTable
          bare
          caption="Kết quả từng kỹ năng"
          rows={Object.entries(r.skills ?? {})}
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
    </>
  )
}
