import { useState } from 'react'
import { ButtonLink, Card, PageHeader } from '../../components/staff'
import { useAssignmentProgress, useClassAssignments, useClassDetail, useGrades } from './api'
import { GradeForm } from './GradeForm'
import { GradeHistory } from './GradeHistory'
import { base, classPath, score } from './format'
import { useSubmission } from './submissionApi'
import { AttemptReviewView } from './AttemptReviewView'
import { useAttemptReview } from './reviewApi'
import { SubmissionView } from './SubmissionView'
import { Gate, useNum } from './ui'

// #61, FR-ASG-03, D-141: chấm bài. Viết/Nói xem bài nộp; bộ câu xem từng câu chỉ đọc (D-174).
export function GradePage() {
  const classId = useNum('classId')
  const id = useNum('assignmentId')
  const attemptId = useNum('attemptId')
  const list = useClassAssignments(classId)
  const rows = useAssignmentProgress(classId, id)
  const grades = useGrades(classId, id, attemptId)
  const detail = useClassDetail(classId)
  const [cancelled, setCancelled] = useState(false)
  const a = list.data?.find((x) => x.id === id)
  const row = rows.data?.find((r) => r.attemptId === attemptId)
  const ai = a?.questionType != null
  const sub = useSubmission(classId, id, attemptId, ai)
  const review = useAttemptReview(classId, id, attemptId, a != null && !ai)
  const max = row?.maxScore ?? null
  return (
    <>
      <PageHeader
        title="Chấm bài và nhận xét"
        subtitle={row ? `Bài của ${row.displayName}. Điểm cuối là điểm của bản sửa mới nhất.` : 'Điểm cuối là điểm của bản sửa mới nhất.'}
        breadcrumb={[{ label: 'Lớp của tôi', to: base }, { label: 'Bài đã giao', to: classPath(classId, '/bai-giao') }, { label: 'Tiến độ nộp bài', to: classPath(classId, `/bai-giao/${id}`) }, { label: row?.displayName ?? 'Chấm bài' }]}
        actions={<ButtonLink to={classPath(classId, `/bai-giao/${id}`)}>Về tiến độ nộp bài</ButtonLink>}
      />
      <div className="grid gap-4 lg:grid-cols-[1fr_360px] lg:items-start">
        <div className="flex min-w-0 flex-col gap-4">
          {ai ? <Gate q={sub}>{(s) => <SubmissionView s={s} />}</Gate> : (
            <Card title="Bài làm của học viên">
              <p className="mb-3 text-[13px] font-bold text-ink">Điểm cuối: {score(row?.finalScore ?? null, max)}</p>
              <Gate q={review}>{(r) => <AttemptReviewView review={r} />}</Gate>
            </Card>
          )}
        </div>
        <div className="flex min-w-0 flex-col gap-4">
          <Card title={`Điểm Cam chấm · ${score(row?.aiScore ?? null, max)}`}>
            <p className="text-[13px] text-ink-secondary">Điểm của Cam được lưu riêng. Điểm cuối: {score(row?.finalScore ?? null, max)}</p>
          </Card>
          {row?.forced ? (
            <Card title="Chấm của giáo viên"><p role="status" className="text-[13px] text-ink-secondary">Bài Luyện ép không có điểm để sửa</p></Card>
          ) : a && <GradeForm key={attemptId} classId={classId} id={id} attemptId={attemptId} max={max} speaking={a.questionType === 'SPEAKING'} readOnly={cancelled || a.status === 'CANCELLED'} onCancelled={() => setCancelled(true)} />}
        </div>
      </div>
      <Gate q={grades}>{(g) => <GradeHistory grades={g} staff={detail.data?.staff ?? []} row={row} />}</Gate>
    </>
  )
}
