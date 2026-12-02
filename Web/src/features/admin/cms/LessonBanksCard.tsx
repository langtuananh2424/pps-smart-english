import { useState } from 'react'
import { Link, useNavigate } from 'react-router'
import { btnOutline, btnPrimary, inputCls, labelCls, Loading, RetryError, Section, WriteError } from '../ui'
import type { LessonView } from './api'
import { small } from './NodeRow'
import { bankWrites, useBanks, useCmsWrite } from './questions/api'
import type { BankView } from './questions/types'
import { StatusPill } from './ui'

const MODE_LABEL: Record<BankView['mode'], string> = {
  PRACTICE: 'Luyện tập',
  EXAM: 'Thi',
}

function AttachedBankRow({ bank }: { bank: BankView }) {
  const toggle = useCmsWrite(() => bankWrites.setPublished(bank.id, bank.status !== 'PUBLISHED'))
  const detach = useCmsWrite(() => bankWrites.patch(bank.id, { clearLesson: true }))
  const live = bank.status === 'PUBLISHED'
  const err = toggle.error ?? detach.error

  return (
    <li className="flex flex-col gap-2 rounded-md border border-line-brand bg-surface p-3">
      <div className="flex flex-col gap-2 sm:flex-row sm:items-center sm:justify-between">
        <div className="flex min-w-0 flex-col gap-1">
          <div className="flex flex-wrap items-center gap-2">
            <span className="break-words font-extrabold text-ink">{bank.title}</span>
            <StatusPill status={bank.status} />
          </div>
          <span className="text-sm font-semibold text-ink-secondary">
            {MODE_LABEL[bank.mode]} · {bank.questionCount} câu{bank.isTrial ? ' · Học thử' : ''}
          </span>
        </div>
        <div className="flex flex-wrap gap-2">
          <Link to={`/quan-tri/cms/ngan-hang/${bank.id}`} className={`${small} !border-brand-strong !text-brand-strong`}>
            Soạn câu hỏi →
          </Link>
          <button type="button" className={small} disabled={toggle.isPending} onClick={() => toggle.mutate()}>
            {live ? 'Ngừng xuất bản' : 'Xuất bản'}
          </button>
          <button type="button" className={small} disabled={detach.isPending} onClick={() => detach.mutate()}>
            Gỡ khỏi bài
          </button>
        </div>
      </div>
      {err && <WriteError error={err} />}
    </li>
  )
}

// Lối tắt quản lý bộ bài tập gắn trực tiếp vào bài giảng (dùng cả trong popup Chỉnh sửa bài giảng lẫn chế độ thu gọn ở cây khóa học, FR-ADM-01/02).
export function LessonBanksCard({ lesson, topicId, compact = false }: { lesson: LessonView; topicId: number; compact?: boolean }) {
  const navigate = useNavigate()
  const q = useBanks(String(topicId))
  const [creating, setCreating] = useState(false)
  const [title, setTitle] = useState('')
  const [isTrial, setIsTrial] = useState(false)
  const [pickId, setPickId] = useState('')
  const [clientErr, setClientErr] = useState('')

  const create = useCmsWrite((body: object) => bankWrites.create(topicId, body))
  const attach = useCmsWrite((bankId: number) => bankWrites.patch(bankId, { lessonId: lesson.id }))

  const all = q.data ?? []
  const attached = all.filter((b) => b.lessonId === lesson.id)
  const unattached = all.filter((b) => b.lessonId == null && b.purpose === 'COURSE')

  const openCreate = () => {
    setTitle(`Bài tập: ${lesson.title}`)
    setIsTrial(false)
    setClientErr('')
    create.reset()
    setCreating(true)
  }

  const submitCreate = async (e: React.FormEvent) => {
    e.preventDefault()
    const clean = title.trim()
    if (!clean) {
      setClientErr('Vui lòng nhập tên bộ bài tập')
      return
    }
    setClientErr('')
    const created = await create
      .mutateAsync({ title: clean, lessonId: lesson.id, mode: 'PRACTICE', playbackMode: 'FREE', isTrial })
      .catch(() => null)
    if (created) navigate(`/quan-tri/cms/ngan-hang/${created.id}`)
  }

  const attachExisting = async () => {
    if (!pickId) return
    const ok = await attach.mutateAsync(Number(pickId)).catch(() => null)
    if (ok) setPickId('')
  }

  const inner = (
    <>
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        {compact ? (
          <h3 className="text-sm font-black text-ink">Bài tập gắn kèm ({attached.length})</h3>
        ) : (
          <p className="text-sm font-semibold text-ink-secondary">
            Bộ câu hỏi học viên làm sau khi xem xong bài giảng này (hiển thị khi đã xuất bản).
          </p>
        )}
        {!creating && (
          <button type="button" onClick={openCreate} className={`${btnOutline} !h-11 shrink-0 self-start sm:self-auto`}>
            + Tạo bộ bài tập
          </button>
        )}
      </div>

      {q.isPending ? (
        <Loading />
      ) : q.isError ? (
        <RetryError error={q.error} onRetry={() => q.refetch()} />
      ) : (
        <>
          {attached.length === 0 ? (
            !creating && <p className="text-sm font-semibold text-ink-secondary">Chưa có bộ bài tập nào gắn với bài giảng này.</p>
          ) : (
            <ul className="flex flex-col gap-2">
              {attached.map((b) => (
                <AttachedBankRow key={b.id} bank={b} />
              ))}
            </ul>
          )}

          {attached.length > 1 && (
            <p className="rounded-md border border-line-brand bg-subtle px-3 py-2 text-xs font-bold text-ink-secondary">
              Lưu ý: Màn hình học viên chỉ đặt nút làm bài nhanh cho bộ đầu tiên dưới video; nên giữ 1 bộ bài tập chính cho mỗi bài giảng.
            </p>
          )}

          {unattached.length > 0 && !creating && (
            <div className="flex flex-wrap items-end gap-2 pt-1">
              <label className="flex min-w-[220px] flex-1 flex-col gap-1 text-xs font-extrabold text-ink-secondary">
                Hoặc gắn bộ có sẵn trong chủ đề
                <select value={pickId} onChange={(e) => setPickId(e.target.value)} className={`${inputCls} !min-h-[44px]`}>
                  <option value="">Chọn bộ chưa gắn bài...</option>
                  {unattached.map((b) => (
                    <option key={b.id} value={b.id}>
                      {b.title} ({b.questionCount} câu)
                    </option>
                  ))}
                </select>
              </label>
              <button type="button" onClick={attachExisting} disabled={!pickId || attach.isPending} className={small}>
                Gắn vào bài
              </button>
            </div>
          )}
          {attach.isError && <WriteError error={attach.error} />}
        </>
      )}

      {creating && (
        <form onSubmit={submitCreate} className="flex flex-col gap-3 rounded-md border border-line-brand bg-page p-3">
          <div className="flex flex-col gap-1.5">
            <label htmlFor="lb-title" className={labelCls}>
              Tên bộ bài tập
            </label>
            <input
              id="lb-title"
              maxLength={200}
              value={title}
              onChange={(e) => setTitle(e.target.value)}
              className={inputCls}
              placeholder="Ví dụ: Bài tập từ kết nối bài 1"
            />
            {clientErr && (
              <p role="alert" className="text-sm font-bold text-danger-fg">
                {clientErr}
              </p>
            )}
          </div>
          <label className="flex min-h-10 items-center gap-2 text-sm font-extrabold text-ink">
            <input type="checkbox" checked={isTrial} onChange={(e) => setIsTrial(e.target.checked)} />
            Cho học thử
          </label>
          {create.isError && <WriteError error={create.error} />}
          <div className="flex flex-wrap gap-2">
            <button type="submit" disabled={create.isPending} className={btnPrimary}>
              Tạo &amp; soạn câu hỏi
            </button>
            <button type="button" onClick={() => setCreating(false)} className={btnOutline}>
              Hủy
            </button>
          </div>
        </form>
      )}

      {!compact && (
        <p className="text-xs font-semibold text-ink-secondary">
          Mẹo: Nếu bài tập dùng câu hỏi Video từ kết nối hoặc Video phản xạ, bạn cần gắn video riêng ở Nhóm câu trong màn soạn câu hỏi.
        </p>
      )}
    </>
  )

  if (compact) {
    return <div className="flex flex-col gap-2.5 rounded-md border border-line-brand bg-page p-3">{inner}</div>
  }

  return <Section title="Bài tập gắn kèm">{inner}</Section>
}
