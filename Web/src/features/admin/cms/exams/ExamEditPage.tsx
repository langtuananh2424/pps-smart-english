import { useEffect, useRef, useState, type FormEvent } from 'react'
import { Link, useParams } from 'react-router'
import { Button, Card, PageHeader, Status, staffIcon } from '../../../../components/staff'
import { Loading, RetryError } from '../../ui'
import { BankEditorModal, useBankModal } from '../questions/BankEditorModal'
import { AttachPanel } from './AttachPanel'
import { examApi, isPlacement, SKILL_LABEL, useBankDetail, useExamWrite, usePlacementConfig, type Bank } from './api'
import { BankBandRules } from './BankBandRules'
import { LevelRules } from './LevelRules'
import { PublishPanel } from './PublishPanel'
import { ErrorText, Field } from './ui'

const minutesOf = (sec: number | null) => (sec ? String(Math.round((sec / 60) * 100) / 100) : '')

// Sửa tên và thời gian. Thời gian đã đặt thì không xóa về "không giới hạn" được (BE chỉ nhận số >= 1 giây).
function PropsForm({ bank }: { bank: Bank }) {
  const [title, setTitle] = useState(bank.title)
  const [minutes, setMinutes] = useState(minutesOf(bank.timeLimitSec))
  const write = useExamWrite((b: { title?: string; timeLimitSec?: number }) => examApi.patchBank(bank.id, b))
  const mins = Number(minutes)
  const timeOk = minutes === '' ? bank.timeLimitSec === null : mins > 0
  const valid = title.trim() !== '' && timeOk
  const submit = (e: FormEvent) => {
    e.preventDefault()
    if (valid) write.mutate({ title: title.trim(), ...(minutes === '' ? {} : { timeLimitSec: Math.round(mins * 60) }) })
  }
  return (
    <form onSubmit={submit}>
      <Card
        title="Thuộc tính đề"
        action={
          <Button type="submit" variant="primary" disabled={!valid || write.isPending}>
            Lưu
          </Button>
        }
      >
        <div className="mb-3 flex flex-col gap-3 md:flex-row">
          <Field label="Tên đề" value={title} onChange={(e) => setTitle(e.target.value)} maxLength={200} />
          <Field
            label="Thời gian làm bài (phút)"
            type="number"
            min={1}
            step="any"
            value={minutes}
            onChange={(e) => setMinutes(e.target.value)}
            hint={bank.timeLimitSec ? 'Đã đặt giới hạn thì chỉ sửa được, không bỏ giới hạn.' : 'Để trống = không giới hạn.'}
          />
        </div>
        <ErrorText error={write.error} />
        {write.isSuccess && <p role="status" className="mt-3 text-[13px] font-bold text-brand-strong">Đã lưu.</p>}
      </Card>
    </form>
  )
}

function RetakeSummary() {
  const q = usePlacementConfig()
  if (!q.data) return null
  return (
    <Card title="Cấu hình đề đầu vào">
      <p className="text-[13px] text-ink-secondary">
        Số lần làm lại tối đa: {q.data.maxRetakes === null ? 'không cho làm lại' : q.data.maxRetakes}.{' '}
        <Link to="/quan-tri/cms/de-thi/quy-doi" className="font-bold text-brand-strong hover:underline">
          Sửa quy đổi và số lần làm lại
        </Link>
      </p>
    </Card>
  )
}

// FR-ADM-06 (Figma 482:17010): soạn thuộc tính, xem câu, gắn vào khóa, xuất bản.
export function ExamEditPage() {
  const { bankId = '' } = useParams()
  const q = useBankDetail(bankId)
  const modal = useBankModal('soan')
  const open = modal.openId !== null
  const wasOpen = useRef(false)
  const { refetch } = q
  // Câu hỏi sửa trong popup nằm ở query khác (cms-exams); làm mới khi popup đóng, kể cả đóng bằng nút Back.
  useEffect(() => {
    if (wasOpen.current && !open) void refetch()
    wasOpen.current = open
  }, [open, refetch])
  if (q.isPending) return <Loading />
  if (q.isError) return <RetryError error={q.error} onRetry={() => q.refetch()} />
  const { bank, questions } = q.data
  return (
    <div className="flex flex-col gap-4">
      <PageHeader
        breadcrumb={[{ label: 'Đề thi', to: '/quan-tri/cms/de-thi' }, { label: bank.title }]}
        title={bank.title}
        status={<Status tone={bank.status === 'PUBLISHED' ? 'success' : 'neutral'}>{bank.status === 'PUBLISHED' ? 'Xuất bản' : 'Nháp'}</Status>}
        subtitle={`${isPlacement(bank) ? `Đầu vào · ${bank.placementKind}` : 'Đề trong khóa'} · ${bank.questionCount} câu`}
        actions={
          <Button icon={staffIcon.edit} onClick={() => modal.open(1)}>
            Soạn câu hỏi
          </Button>
        }
      />
      <div className="grid items-start gap-4 lg:grid-cols-2">
        <PropsForm key={`${bank.id}-${bank.title}-${bank.timeLimitSec}`} bank={bank} />
        <Card title={`Câu hỏi (${questions.length})`}>
          {questions.length === 0 ? (
            <p className="text-[13px] text-ink-secondary">Đề chưa có câu hỏi.</p>
          ) : (
            <ol className="list-decimal pl-6">
              {questions.map((c) => (
                <li key={c.id} className="py-1 text-[13px] text-ink">
                  <span className="break-words">{c.prompt}</span>{' '}
                  <span className="text-xs text-ink-muted">
                    ({SKILL_LABEL[c.skill] ?? c.skill} · {c.type})
                  </span>
                </li>
              ))}
            </ol>
          )}
        </Card>
        {isPlacement(bank) ? <RetakeSummary /> : <AttachPanel bank={bank} />}
        {!isPlacement(bank) && <BankBandRules bankId={bank.id} />}
        {isPlacement(bank) && bank.placementKind === 'CEFR' && <LevelRules bankId={bank.id} skills={[...new Set(questions.map((q) => q.skill))]} />}
        <PublishPanel detail={q.data} />
      </div>
      {open && <BankEditorModal bankId={String(bank.id)} onClose={modal.close} />}
    </div>
  )
}
