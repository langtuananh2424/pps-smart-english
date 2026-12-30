import { useCallback, useEffect, useState } from 'react'
import { useBlocker, useParams } from 'react-router'
import { Card, KeyValue, PageHeader } from '../../../components/staff'
import { ApiError } from '../../../lib/api'
import type { BankGroup } from '../../practice/types'
import { confirmDiscard } from '../AdminDialog'
import { SKILL_LABEL } from '../cms/exams/api'
import { Loading, RetryError } from '../ui'
import { placementWrites, useGradingDetail, type GradingDetail, type WritingQuestion } from './api'
import { NO_NAME, scoreText } from './cells'
import { GradePanel } from './GradePanel'
import { QuestionContent } from './QuestionContent'
import { SpeakingPanel } from './SpeakingPanel'
import { inSkillOrder } from '../../placement/labels'
import { vnFull } from './vnTime'
import { sessionTitle } from './sessionCells'

const LIST_CRUMB = { label: 'Chấm đầu vào', to: '/quan-tri/dau-vao/cham' }

// Bài viết là chữ thuần do người làm nhập: chỉ render bằng React, giữ xuống dòng.
function Answer({ q, group, no }: { q: WritingQuestion; group?: BankGroup; no: number }) {
  return (
    <Card title={`Bài ${no}`}>
      <div className="grid gap-4 md:grid-cols-2">
        <section aria-label={`Đề bài ${no}`} className="flex min-w-0 flex-col gap-2 text-[14px] text-ink">
          <QuestionContent q={q} group={group} />
        </section>
        <section aria-label={`Bài viết ${no}`} className="flex min-w-0 flex-col gap-2 rounded-[8px] bg-page p-3">
          <p className="text-[13px] font-bold text-ink-secondary">
            {q.wordCount} từ{q.payload?.requiredWords ? ` (yêu cầu ${q.payload.requiredWords})` : ''}
          </p>
          <p className="whitespace-pre-wrap break-words text-[15px] leading-6 text-ink">{q.text || <em className="text-ink-muted">Để trống</em>}</p>
        </section>
      </div>
    </Card>
  )
}

// Một lần hỏi khi rời trang, nêu đúng phần còn chưa lưu.
function useLeaveWarning() {
  const [dirty, setDirty] = useState({ viet: false, noi: false })
  const onDirty = useCallback((id: 'viet' | 'noi', value: boolean) => setDirty((d) => (d[id] === value ? d : { ...d, [id]: value })), [])
  const parts = [dirty.viet && 'Viết', dirty.noi && 'Nói'].filter(Boolean).join(', ')
  const blocker = useBlocker(({ currentLocation, nextLocation }) => currentLocation.pathname !== nextLocation.pathname && !confirmDiscard(!!parts, `Rời trang? Điểm ${parts} chưa lưu sẽ mất.`))
  useEffect(() => {
    if (blocker.state === 'blocked') blocker.reset()
  }, [blocker])
  useEffect(() => {
    if (!parts) return
    const warn = (e: BeforeUnloadEvent) => e.preventDefault()
    window.addEventListener('beforeunload', warn)
    return () => window.removeEventListener('beforeunload', warn)
  }, [parts])
  return onDirty
}

function Grading({ data: d }: { data: GradingDetail }) {
  // Đề và bài nộp không đổi: giữ bản đầu để tự làm mới không đổi URL ảnh ký sẵn.
  const [writing, setWriting] = useState(d.writing)
  if (!writing && d.writing) setWriting(d.writing)
  const onDirty = useLeaveWarning()
  const name = d.fullName || NO_NAME

  return (
    <>
      <PageHeader breadcrumb={[LIST_CRUMB, { label: name }]} title={name} />
      <Card title="Thông tin">
        <KeyValue
          items={[
            { label: 'Số điện thoại', value: d.phone ? <a href={`tel:${d.phone}`} className="text-brand-strong underline">{d.phone}</a> : '—' },
            { label: 'Đề', value: d.testTitle },
            { label: 'Ca', value: d.sessionId == null ? '—' : sessionTitle(d.sessionId, d.sessionName) },
            { label: 'Nộp lúc', value: vnFull(d.submittedAt) },
            ...inSkillOrder(d.skills).map(([skill, s]) => ({ label: SKILL_LABEL[skill] ?? skill, value: scoreText(s.band, s.level) })),
          ]}
        />
      </Card>
      {writing && (
        <GradePanel
          id="viet"
          label="Viết"
          part={d}
          cefr={d.kind === 'CEFR'}
          claim={() => placementWrites.claim(d.attemptId)}
          release={() => placementWrites.release(d.attemptId)}
          grade={(body) => placementWrites.grade(d.attemptId, body)}
          onDirty={onDirty}
        >
          {writing.questions.map((q, i) => <Answer key={q.id} q={q} group={writing.groups?.find((g) => g.id === q.groupId)} no={i + 1} />)}
        </GradePanel>
      )}
      {d.speaking && <SpeakingPanel attemptId={d.attemptId} sessionId={d.sessionId} part={d.speaking} cefr={d.kind === 'CEFR'} onDirty={onDirty} />}
    </>
  )
}

export function PlacementGradingDetailPage() {
  const { id = '' } = useParams()
  const q = useGradingDetail(id)
  // Lỗi khi tự làm mới vẫn giữ màn đang chấm, không mất chữ đã gõ.
  if (q.data) return <Grading key={q.data.attemptId} data={q.data} />
  if (q.isPending) return <Loading text="Đang tải bài…" />
  if (q.error instanceof ApiError && q.error.status === 404) {
    return (
      <>
        <PageHeader title="Chấm đầu vào" breadcrumb={[LIST_CRUMB]} />
        <p role="alert" className="font-bold text-ink-secondary">Không tìm thấy bài.</p>
      </>
    )
  }
  return <RetryError error={q.error} onRetry={() => q.refetch()} title="Không thể tải bài" />
}
