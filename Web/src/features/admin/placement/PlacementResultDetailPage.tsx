import { inSkillOrder } from '../../placement/labels'
import { useState } from 'react'
import { Link, useParams } from 'react-router'
import { Button, Card, DataTable, KeyValue, PageHeader } from '../../../components/staff'
import { ApiError } from '../../../lib/api'
import { percent } from '../../exercises/format'
import { formatBand } from '../../courses/format'
import { formatScore } from '../../practice/ResultView'
import { useMyPermissions } from '../api'
import { SKILL_LABEL } from '../cms/exams/api'
import { Loading, RetryError } from '../ui'
import { placementWrites, usePlacementDetail, usePlacementWrite, type PlacementDetail } from './api'
import { AttemptStatus, linkName, NO_NAME, scoreText } from './cells'
import { ConfirmDialog } from './ConfirmDialog'
import { sessionLabel, vnFull } from './vnTime'

const LIST_CRUMB = { label: 'Kết quả đầu vào', to: '/quan-tri/dau-vao/ket-qua' }
const SEATED: PlacementDetail['status'][] = ['NEED_WRITING', 'WRITING', 'BOOKED', 'SPEAKING']

function RemoveSeat({ detail: d, onClose }: { detail: PlacementDetail; onClose: () => void }) {
  const write = usePlacementWrite()
  return (
    <ConfirmDialog
      title="Gỡ khỏi ca?"
      subtitle={`${d.fullName || NO_NAME} · ${sessionLabel(d.session!)}`}
      confirmLabel="Gỡ chỗ"
      busy={write.isPending}
      error={write.error}
      onClose={onClose}
      onConfirm={() => write.mutate(() => placementWrites.removeFromSession(d.session!.id, d.id), { onSuccess: onClose })}
    >
      Người này phải chọn ca khác. Hãy gọi báo cho họ.
    </ConfirmDialog>
  )
}

// FR-ADM-06 (D-262): chi tiết một lượt, hiện đủ số điện thoại; không có câu trả lời.
export function PlacementResultDetailPage() {
  const { id = '' } = useParams()
  const q = usePlacementDetail(id)
  const r = q.data
  const canManage = useMyPermissions().data?.has('cms.manage')
  const [removing, setRemoving] = useState(false)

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
        // Còn giữ chỗ và chưa có band Nói; đã được mời thì máy chủ từ chối.
        actions={canManage && r.session && SEATED.includes(r.status) && r.manualSkills?.SPEAKING?.band == null && <Button variant="danger" onClick={() => setRemoving(true)}>Gỡ chỗ</Button>}
      />
      <Card title="Thông tin">
        <KeyValue
          items={[
            { label: 'Số điện thoại', value: r.phone ? <a href={`tel:${r.phone}`} className="text-brand-strong underline">{r.phone}</a> : '—' },
            { label: 'Đối tượng', value: r.guest ? 'Khách' : 'Học viên' },
            { label: 'Đề', value: `${r.testTitle} (${r.kind})` },
            { label: 'Bắt đầu', value: vnFull(r.startedAt) },
            { label: 'Nộp lúc', value: vnFull(r.submittedAt) },
            { label: 'Kết quả chung', value: scoreText(r.overallBand, r.overallLevel) },
            ...(r.link
              ? [{
                  label: 'Link',
                  value: canManage ? (
                    <Link to={`/quan-tri/dau-vao/link/${r.link.id}`} className="break-words text-brand-strong underline">{linkName(r.link)}</Link>
                  ) : (
                    <span className="break-words">{linkName(r.link)}</span>
                  ),
                }]
              : []),
            ...(r.session ? [{ label: 'Ca thi Nói', value: sessionLabel(r.session) }] : []),
            ...(r.pendingSkills?.length ? [{ label: 'Chờ điểm', value: r.pendingSkills.map((k) => SKILL_LABEL[k] ?? k).join(', ') }] : []),
            ...(r.examCode ? [{ label: 'Mã dự thi', value: <span className="font-mono tracking-wider">{r.examCode}</span> }] : []),
          ]}
        />
      </Card>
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
          <p className="text-[15px] font-bold text-ink">{m?.band != null ? `Band ${formatBand(m.band)}` : 'Chưa có điểm.'}</p>
          {m?.comment && <p className="mt-2 whitespace-pre-wrap break-words text-[14px] text-ink">{m.comment}</p>}
        </Card>
      ))}
      {removing && <RemoveSeat detail={r} onClose={() => setRemoving(false)} />}
    </>
  )
}
