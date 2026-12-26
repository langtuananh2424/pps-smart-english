import { useEffect, useRef, useState } from 'react'
import { Button, Card, Field, RowMenu, Select, staffIcon } from '../../../components/staff'
import { useMyPermissions } from '../api'
import { Loading, RetryError, WriteError } from '../ui'
import type { LessonView } from './api'
import { bankWrites, useBanks, useCmsWrite } from './questions/api'
import { useBankModal } from './questions/BankEditorModal'
import type { BankView } from './questions/types'
import { staffLabelCls, StatusPill } from './ui'

const MODE_LABEL: Record<BankView['mode'], string> = {
  PRACTICE: 'Luyện tập',
  EXAM: 'Thi',
}

function AttachedBankRow({ bank, onOpen }: { bank: BankView; onOpen: (id: number) => void }) {
  const toggle = useCmsWrite(() => bankWrites.setPublished(bank.id, bank.status !== 'PUBLISHED'))
  const detach = useCmsWrite(() => bankWrites.patch(bank.id, { clearLesson: true }))
  const live = bank.status === 'PUBLISHED'
  const err = toggle.error ?? detach.error

  return (
    <li className="flex flex-col gap-2 rounded-[8px] border border-line bg-surface p-3">
      <div className="flex items-center justify-between gap-3">
        <div className="flex min-w-0 flex-col gap-1">
          <div className="flex flex-wrap items-center gap-2">
            <span className="break-words font-extrabold text-ink">{bank.title}</span>
            <StatusPill status={bank.status} />
          </div>
          <span className="text-[13px] text-ink-secondary">
            {MODE_LABEL[bank.mode]} · {bank.questionCount} câu{bank.isTrial ? ' · Học thử' : ''}
          </span>
        </div>
        <div className="flex shrink-0 items-center gap-1">
          <Button icon={staffIcon.edit} onClick={() => onOpen(bank.id)}>
            Soạn câu
          </Button>
          <RowMenu
            label={`Thao tác ${bank.title}`}
            items={[
              { label: live ? 'Ngừng xuất bản' : 'Xuất bản', icon: staffIcon.unpublish, disabled: toggle.isPending, onSelect: () => toggle.mutate() },
              { label: 'Gỡ khỏi bài', icon: staffIcon.delete, danger: true, disabled: detach.isPending, onSelect: () => detach.mutate() },
            ]}
          />
        </div>
      </div>
      {err && <WriteError error={err} />}
    </li>
  )
}

// Popup tạo nhanh bộ bài tập gắn vào bài giảng; tạo xong mở popup soạn câu hỏi của bộ mới.
function CreateBankDialog({ lesson, topicId, onClose, onCreated }: { lesson: LessonView; topicId: number; onClose: () => void; onCreated: (id: number) => void }) {
  const ref = useRef<HTMLFormElement>(null)
  const [title, setTitle] = useState(`Bài tập: ${lesson.title}`)
  const [isTrial, setIsTrial] = useState(false)
  const canTrial = !!useMyPermissions().data?.has('cms.manage') // D-260
  const [clientErr, setClientErr] = useState('')
  const create = useCmsWrite((body: object) => bankWrites.create(topicId, body))

  useEffect(() => {
    ref.current?.focus()
    // Capture + stopPropagation để Esc chỉ đóng popup này, không đóng popup bài giảng bên dưới.
    const esc = (e: KeyboardEvent) => {
      if (e.key !== 'Escape') return
      e.stopPropagation()
      onClose()
    }
    window.addEventListener('keydown', esc, true)
    return () => window.removeEventListener('keydown', esc, true)
  }, [onClose])

  const submit = async (e: React.FormEvent) => {
    e.preventDefault()
    const clean = title.trim()
    if (!clean) {
      setClientErr('Vui lòng nhập tên bộ bài tập')
      return
    }
    setClientErr('')
    const created = await create.mutateAsync({ title: clean, lessonId: lesson.id, mode: 'PRACTICE', playbackMode: 'FREE', ...(canTrial ? { isTrial } : {}) }).catch(() => null)
    if (created) onCreated(created.id)
  }

  return (
    <div
      onMouseDown={(e) => {
        if (e.target === e.currentTarget) onClose()
      }}
      className="fixed inset-0 z-[55] grid place-items-center overflow-y-auto bg-ink/50 p-4"
    >
      <form
        ref={ref}
        tabIndex={-1}
        role="dialog"
        aria-modal="true"
        aria-labelledby="lb-dialog-title"
        onSubmit={submit}
        className="flex w-full max-w-lg flex-col gap-4 rounded-[12px] bg-surface p-5 outline-none md:p-6"
      >
        <h2 id="lb-dialog-title" className="text-[18px] font-extrabold text-ink">
          Tạo bộ bài tập
        </h2>
        <div className="flex flex-col gap-1.5">
          <label htmlFor="lb-title" className={staffLabelCls}>
            Tên bộ bài tập
          </label>
          <Field id="lb-title" maxLength={200} value={title} onChange={(e) => setTitle(e.target.value)} placeholder="Ví dụ: Bài tập từ kết nối bài 1" />
          {clientErr && (
            <p role="alert" className="text-xs font-bold text-danger-fg">
              {clientErr}
            </p>
          )}
        </div>
        {canTrial && (
          <label className="flex min-h-11 md:min-h-10 items-center gap-2 text-[13px] font-bold text-ink">
            <input type="checkbox" checked={isTrial} onChange={(e) => setIsTrial(e.target.checked)} />
            Cho học thử
          </label>
        )}
        {create.isError && <WriteError error={create.error} />}
        <div className="flex justify-end gap-3">
          <Button onClick={onClose}>Hủy</Button>
          <Button type="submit" variant="primary" disabled={create.isPending}>
            Tạo &amp; soạn
          </Button>
        </div>
      </form>
    </div>
  )
}

// Lối tắt quản lý bộ bài tập gắn trực tiếp vào bài giảng (dùng cả trong popup Chỉnh sửa bài giảng lẫn chế độ thu gọn ở cây khóa học, FR-ADM-01/02).
export function LessonBanksCard({ lesson, topicId, compact = false }: { lesson: LessonView; topicId: number; compact?: boolean }) {
  const bank = useBankModal()
  const q = useBanks(String(topicId))
  const [creating, setCreating] = useState(false)
  const [pickId, setPickId] = useState('')

  const attach = useCmsWrite((bankId: number) => bankWrites.patch(bankId, { lessonId: lesson.id }))

  const all = q.data ?? []
  const attached = all.filter((b) => b.lessonId === lesson.id)
  const unattached = all.filter((b) => b.lessonId == null && b.purpose === 'COURSE')

  const attachExisting = async () => {
    if (!pickId) return
    const ok = await attach.mutateAsync(Number(pickId)).catch(() => null)
    if (ok) setPickId('')
  }

  const createBtn = (
    <Button icon={staffIcon.plus} onClick={() => setCreating(true)} className="shrink-0 self-start sm:self-auto">
      Tạo bộ bài tập
    </Button>
  )

  const inner = (
    <>
      {compact ? (
        <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
          <h3 className="text-[13px] font-extrabold text-ink">Bài tập gắn kèm ({attached.length})</h3>
          {createBtn}
        </div>
      ) : (
        <p className="text-[13px] text-ink-secondary">Bộ câu hỏi học viên làm sau khi xem xong bài giảng này (hiển thị khi đã xuất bản).</p>
      )}

      {q.isPending ? (
        <Loading />
      ) : q.isError ? (
        <RetryError error={q.error} onRetry={() => q.refetch()} />
      ) : (
        <>
          {attached.length === 0 ? (
            <p className="text-[13px] text-ink-secondary">Chưa có bộ bài tập nào gắn với bài giảng này.</p>
          ) : (
            <ul className="flex flex-col gap-2">
              {attached.map((b) => (
                <AttachedBankRow key={b.id} bank={b} onOpen={bank.open} />
              ))}
            </ul>
          )}

          {attached.length > 1 && (
            <p className="rounded-[8px] border border-line bg-subtle px-3 py-2 text-xs font-bold text-ink-secondary">
              Lưu ý: Màn hình học viên chỉ đặt nút làm bài nhanh cho bộ đầu tiên dưới video; nên giữ 1 bộ bài tập chính cho mỗi bài giảng.
            </p>
          )}

          {unattached.length > 0 && (
            <div className="flex flex-wrap items-end gap-2 pt-1">
              <label className="flex min-w-[220px] flex-1 flex-col gap-1.5 text-xs font-bold text-ink-secondary">
                Hoặc gắn bộ có sẵn trong chủ đề
                <Select value={pickId} onChange={(e) => setPickId(e.target.value)}>
                  <option value="">Chọn bộ chưa gắn bài...</option>
                  {unattached.map((b) => (
                    <option key={b.id} value={b.id}>
                      {b.title} ({b.questionCount} câu)
                    </option>
                  ))}
                </Select>
              </label>
              <Button onClick={attachExisting} disabled={!pickId || attach.isPending}>
                Gắn vào bài
              </Button>
            </div>
          )}
          {attach.isError && <WriteError error={attach.error} />}
        </>
      )}

      {creating && (
        <CreateBankDialog
          lesson={lesson}
          topicId={topicId}
          onClose={() => setCreating(false)}
          onCreated={(id) => {
            setCreating(false)
            bank.open(id)
          }}
        />
      )}

      {!compact && (
        <p className="text-xs text-ink-secondary">
          Đặt câu trắc nghiệm hoặc câu Video phản xạ trong nhóm có video.
        </p>
      )}
    </>
  )

  if (compact) {
    return <div className="flex flex-col gap-2.5 rounded-[8px] border border-line bg-page p-3">{inner}</div>
  }

  return (
    <Card title="Bài tập" action={createBtn}>
      <div className="flex flex-col gap-3">{inner}</div>
    </Card>
  )
}
