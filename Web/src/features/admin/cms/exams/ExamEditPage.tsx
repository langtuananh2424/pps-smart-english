import { useEffect, useRef, useState, type FormEvent } from 'react'
import { Link, useParams } from 'react-router'
import { Button, ButtonLink, Card, DataTable, PageHeader, Pager, Status, staffIcon, usePageSize } from '../../../../components/staff'
import { Loading, RetryError } from '../../ui'
import { typeLabel } from '../questions/types'
import { BankEditorModal, useBankModal } from '../questions/BankEditorModal'
import { AttachPanel } from './AttachPanel'
import { examApi, isPlacement, SKILL_LABEL, useBankDetail, useExamWrite, usePlacementConfig, type Bank, type BankPatch, type BankQuestion } from './api'
import { BankBandRules } from './BankBandRules'
import { LevelRules } from './LevelRules'
import { PublishPanel } from './PublishPanel'
import { ErrorText, Field } from './ui'

const minutesOf = (sec: number | null) => (sec ? String(Math.round((sec / 60) * 100) / 100) : '')

// D-263: thời gian từng phần cho ca thi; để trống thì theo mặc định (phút).
const PART_DEFAULTS: [string, number][] = [['LISTENING', 30], ['READING', 60], ['GRAMMAR', 30]]

// Sửa tên và thời gian. Thời gian đã đặt thì không xóa về "không giới hạn" được (BE chỉ nhận số >= 1 giây).
function PropsForm({ bank }: { bank: Bank }) {
  const [title, setTitle] = useState(bank.title)
  const [minutes, setMinutes] = useState(minutesOf(bank.timeLimitSec))
  const [writing, setWriting] = useState(minutesOf(bank.writingTimeLimitSec ?? null))
  const [parts, setParts] = useState(() => Object.fromEntries(PART_DEFAULTS.map(([s]) => [s, minutesOf(bank.skillTimeLimits?.[s] ?? null)])))
  const write = useExamWrite((b: BankPatch) => examApi.patchBank(bank.id, b))
  const mins = Number(minutes)
  const timeOk = minutes === '' ? bank.timeLimitSec === null : mins > 0
  const ielts = isPlacement(bank) && bank.placementKind === 'IELTS'
  const writingOk = writing === '' ? !bank.writingTimeLimitSec : Number(writing) > 0
  const limits = Object.fromEntries(Object.entries(parts).filter(([, v]) => v !== '').map(([s, v]) => [s, Math.round(Number(v) * 60)]))
  const valid = title.trim() !== '' && timeOk && writingOk && Object.values(limits).every((sec) => sec > 0)
  const submit = (e: FormEvent) => {
    e.preventDefault()
    if (!valid) return
    write.mutate({
      title: title.trim(),
      ...(minutes === '' ? {} : { timeLimitSec: Math.round(mins * 60) }),
      ...(ielts && writing !== '' ? { writingTimeLimitSec: Math.round(Number(writing) * 60) } : {}),
      // Gửi cả bảng: ô xóa trống thì phần đó về mặc định.
      ...(ielts && (Object.keys(limits).length || Object.keys(bank.skillTimeLimits ?? {}).length) ? { skillTimeLimits: limits } : {}),
    })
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
        <div className="flex flex-col gap-3 md:flex-row lg:flex-col">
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
          {ielts && (
            <fieldset className="flex min-w-0 flex-1 flex-col gap-3">
              <legend className="mb-1 text-[13px] font-bold text-ink">Thời gian từng phần</legend>
              <p className="text-xs text-ink-muted">Thời gian chung dùng cho bài mở cho mọi người. Thời gian từng phần dùng cho ca thi.</p>
              {PART_DEFAULTS.map(([skill, fallback]) => (
                <Field
                  key={skill}
                  label={`Thời gian ${SKILL_LABEL[skill]} (phút)`}
                  type="number"
                  min={1}
                  step="any"
                  value={parts[skill]}
                  onChange={(e) => setParts((p) => ({ ...p, [skill]: e.target.value }))}
                  hint={`Để trống = ${fallback}.`}
                />
              ))}
              <Field
                label="Thời gian Viết (phút)"
                type="number"
                min={1}
                step="any"
                value={writing}
                onChange={(e) => setWriting(e.target.value)}
                hint={bank.writingTimeLimitSec ? 'Đã đặt thì chỉ sửa được.' : 'Để trống = 60.'}
              />
            </fieldset>
          )}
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

function QuestionsCard({ questions }: { questions: BankQuestion[] }) {
  const [page, setPage] = useState(1)
  const size = usePageSize()
  const start = (page - 1) * size
  const rows = questions.slice(start, start + size).map((q, i) => ({ ...q, no: start + i + 1 }))
  return (
    <Card title={`Câu hỏi (${questions.length})`} flush>
      <DataTable
        bare
        caption="Câu hỏi của đề"
        rows={rows}
        rowKey={(q) => q.id}
        columns={[
          { key: 'no', header: 'STT', width: 'w-14', render: (q) => q.no },
          { key: 'prompt', header: 'Câu hỏi', render: (q) => <span className="line-clamp-2 min-w-0 break-words text-right md:my-1.5 md:text-left">{q.prompt}</span> },
          { key: 'skill', header: 'Kỹ năng', width: 'w-24', render: (q) => SKILL_LABEL[q.skill] ?? q.skill },
          { key: 'type', header: 'Dạng câu', width: 'w-52', render: (q) => typeLabel(q.type) },
        ]}
        empty={<p className="p-4 text-[13px] text-ink-secondary">Đề chưa có câu hỏi.</p>}
      />
      {questions.length > 0 && (
        <div className="border-t border-line p-3">
          <Pager page={page} total={questions.length} onPage={setPage} />
        </div>
      )}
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
          <>
            <ButtonLink to={`/quan-tri/cms/ngan-hang/${bank.id}/nhap-hang-loat`} icon={staffIcon.upload}>
              Nhập hàng loạt
            </ButtonLink>
            <Button icon={staffIcon.edit} onClick={() => modal.open(1)}>
              Soạn câu hỏi
            </Button>
          </>
        }
      />
      <div className="grid items-start gap-4 lg:grid-cols-[minmax(0,1fr)_360px]">
        <div className="flex min-w-0 flex-col gap-4 lg:order-last">
          <PropsForm key={`${bank.id}-${bank.title}-${bank.timeLimitSec}-${bank.writingTimeLimitSec}-${JSON.stringify(bank.skillTimeLimits)}`} bank={bank} />
          <PublishPanel detail={q.data} />
          {isPlacement(bank) ? <RetakeSummary /> : <AttachPanel bank={bank} />}
        </div>
        <div className="flex min-w-0 flex-col gap-4">
          <QuestionsCard questions={questions} />
          {(!isPlacement(bank) || bank.placementKind === 'IELTS') && <BankBandRules key={bank.id} bankId={bank.id} placement={isPlacement(bank)} />}
          {isPlacement(bank) && bank.placementKind === 'CEFR' && <LevelRules bankId={bank.id} skills={[...new Set(questions.map((q) => q.skill))]} />}
        </div>
      </div>
      {open && <BankEditorModal bankId={String(bank.id)} onClose={modal.close} />}
    </div>
  )
}
