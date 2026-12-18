import { useState } from 'react'
import { Link } from 'react-router'
import cam from '../../../assets/exercises/cam-kinh-lup.webp'
import { chip } from '../../lectures/ui'
import { pillNeutral, pillPrimary } from '../questions/ui'
import type { Bank, ForcedResult } from '../types'
import { useBackTo } from '../useBackTo'
import { UnitNextSlot } from '../../lectures/unitNext'
import { ForcedPartPopup } from './ForcedPartPopup'
import { HardList } from './HardRow'

interface Props {
  bank: Bank
  attemptId: number
  forced: ForcedResult
  onRetry: (partIds?: number[]) => void
  busy?: boolean
  error?: string | null
  past?: boolean // xem lại lượt cũ: vào thẳng tổng kết, không popup
  queue?: number[] // các phần còn chờ trong hàng đợi đang chạy (D-224)
}

type Part = ForcedResult['parts'][number]
const belowPass = (p: Part) => p.passPct != null && p.correct != null && p.total > 0 && (p.correct / p.total) * 100 < p.passPct
// Phần chưa làm cũng có passed=false nhưng không phải "chưa đạt".
const failed = (p: Part) => p.passed === false && p.done !== false

// D-142: Luyện ép chỉ có số câu đúng và đạt/chưa đạt, tuyệt đối không hiện đáp án đúng.
export function ForcedResultView({ bank, attemptId, forced: f, onRetry, busy = false, error = null, queue = [], past = false }: Props) {
  const back = useBackTo()
  // D-225: nhấn thẳng vào phần để làm lại; chỉ part có nhóm mới làm lại riêng được.
  const pickable = f.parts.filter((p) => p.groupId != null)
  const canPick = pickable.length >= 2
  const hasFailing = pickable.some(failed)
  // D-224: nộp từng phần. Popup điểm hiện ngay sau khi nộp một phần; đóng thì xem tổng kết.
  const byPart = f.byPart === true
  const [popup, setPopup] = useState(!past && byPart && f.partRetry === true)
  const undone = pickable.filter((p) => p.done === false).map((p) => p.groupId as number)
  const unfinished = byPart && f.allDone === false
  const correct = f.overallCorrect ?? f.correctCount
  const total = f.overallTotal ?? f.totalCount
  const verdict = f.passed == null ? (unfinished ? 'Còn phần chưa làm' : 'Đã làm xong') : f.passed ? 'Đạt yêu cầu' : 'Chưa đạt yêu cầu'
  const verdictCls = f.passed == null ? 'text-ink' : f.passed ? 'text-success-fg' : 'text-danger-fg'
  const retryAll = (
    <button key="all" type="button" disabled={busy} onClick={() => (byPart ? onRetry(pickable.map((p) => p.groupId as number)) : onRetry())} className={`${(canPick && hasFailing) || unfinished ? pillNeutral : pillPrimary} w-full disabled:opacity-60 md:w-[332px]`}>{canPick ? 'Làm lại cả bài' : 'Làm lại'}</button>
  )
  const resume = (
    <button key="resume" type="button" disabled={busy} onClick={() => onRetry(undone)} className={`${pillPrimary} w-full disabled:opacity-60 md:w-[332px]`}>Làm tiếp</button>
  )
  return (
    <div className="flex flex-1 flex-col bg-page px-4 py-4">
      <main className="mx-auto flex w-full max-w-[900px] flex-col gap-[18px]">
        <header>
          <p className="text-[13px] font-extrabold leading-[18px] text-brand-strong">BÀI TẬP{!byPart && ` · Lần làm thứ ${f.attemptNo}`}</p>
          <h1 className="text-2xl font-black leading-[30px] text-ink md:text-[30px] md:leading-[38px]">{bank.title}</h1>
        </header>

        <section aria-label="Kết quả" className="flex flex-col items-center gap-2.5 p-6 text-center">
          <img src={cam} alt="" width={120} height={120} />
          <p className={`text-3xl font-black ${verdictCls}`}>{verdict}</p>
          <p className="text-5xl font-black text-brand-strong">
            {correct}
            <span className="text-2xl text-ink-muted">/{total}</span>
          </p>
          <p className="text-base font-semibold text-ink-secondary">
            Đúng {total > 0 ? Math.round((correct / total) * 100) : Math.round(f.percent)}% số câu{f.passPct != null && ` · Ngưỡng ${f.passPct}%`}
          </p>
        </section>

        {f.parts.length > 0 && (
          <section aria-label="Theo từng phần" className="flex flex-col gap-2.5">
            <div>
              <h2 className="text-lg font-black text-ink">Theo từng phần</h2>
              {canPick && <p className="text-sm font-semibold text-ink-secondary">Nhấn vào phần để làm lại</p>}
            </div>
            <ul className="flex flex-col gap-2.5">
              {f.parts.map((p, i) => {
                const pick = canPick && p.groupId != null
                const body = (
                  <>
                      <span>
                        <span className="block text-base font-black text-ink">{p.title ?? `Phần ${i + 1}`}</span>
                        {p.passPct != null && <span className="block text-[13px] font-semibold text-ink-secondary">Ngưỡng {p.passPct}%</span>}
                        {!byPart && p.inAttempt === false ? (
                          <span className="block text-[13px] font-semibold text-ink-secondary">Kết quả lượt trước</span>
                        ) : (
                          p.passed && belowPass(p) && <span className="block text-[13px] font-semibold text-ink-secondary">Đã đạt trước đó</span>
                        )}
                      </span>
                    <span className="flex shrink-0 items-center gap-2">
                      {p.correct == null ? <span className="text-base font-black text-ink-secondary">Chưa làm</span> : <span className="text-base font-black text-ink">{p.correct}/{p.total}</span>}
                      {p.passed != null && p.done !== false && <span className={`${chip} ${p.passed ? 'bg-success-bg text-success-fg' : 'bg-danger-bg text-danger-fg'}`}>{p.passed ? 'Đạt' : 'Chưa đạt'}</span>}
                      {pick && <span aria-hidden="true" className="text-xl font-black leading-none text-brand-strong">›</span>}
                    </span>
                  </>
                )
                const row = 'flex min-h-[44px] w-full items-center justify-between gap-3 rounded-lg border-[1.5px] border-line bg-surface px-4 py-3 text-left'
                return (
                  <li key={p.groupId ?? `none-${i}`}>
                    {pick ? <button type="button" disabled={busy} onClick={() => onRetry([p.groupId as number])} className={`${row} hover:border-line-brand hover:bg-subtle disabled:opacity-60`}>{body}</button> : <div className={row}>{body}</div>}
                  </li>
                )
              })}
            </ul>
          </section>
        )}

        {!popup && f.hardQuestions && f.hardQuestions.length > 0 && (
          <section aria-label="Câu sai nhiều" className="flex flex-col gap-2.5">
            <h2 className="text-lg font-black text-ink">Câu sai nhiều</h2>
            <HardList attemptId={attemptId} items={f.hardQuestions} />
          </section>
        )}

        {error && !popup && <p role="alert" className="rounded-md bg-danger-bg px-3 py-2 text-center text-sm font-bold text-danger">{error}</p>}
        <div className="flex flex-wrap justify-center gap-3 pb-4">
          {unfinished && undone.length > 0 && resume}
          {retryAll}
          <UnitNextSlot />
          <Link to={back.to} className={`${pillNeutral} w-full md:w-auto`}>{back.label}</Link>
        </div>
      </main>
      {popup && <ForcedPartPopup forced={f} attemptId={attemptId} queue={queue} busy={busy} error={error} onRetry={onRetry} onClose={() => setPopup(false)} />}
    </div>
  )
}
