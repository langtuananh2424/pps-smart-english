import { chip, chipTone } from '../../lectures/ui'
import type { SpeakingResult } from '../../speaking/types'
import type { AiOutcome } from '../useAiOutcomes'
import type { Bank } from '../types'
import { MEANING_LABEL, seconds, SPEED_LABEL } from './labels'

const avg = (xs: number[]) => (xs.length ? xs.reduce((a, b) => a + b, 0) / xs.length : null)

// Tổng hợp cả bộ: phát âm và trôi chảy trung bình, số câu đúng ý, phản xạ trung bình (bỏ câu không có số).
export function summarize(results: SpeakingResult[]) {
  return {
    pronunciation: avg(results.flatMap((r) => (r.pronunciationScore != null ? [r.pronunciationScore * 100] : []))),
    fluency: avg(results.flatMap((r) => (r.fluency ? [r.fluency.band] : []))),
    rightCount: results.filter((r) => r.reflex?.meaning === 'RIGHT').length,
    reflexMs: avg(results.flatMap((r) => (r.reflex?.ms != null ? [r.reflex.ms] : []))),
  }
}

const Stat = ({ label, value }: { label: string; value: string }) => (
  <div className="flex flex-col"><dt className="text-xs font-extrabold text-ink-secondary">{label}</dt><dd className="text-lg font-black text-ink">{value}</dd></div>
)

// Kết quả bộ phản xạ (D-183): tổng hợp + từng câu, bấm để xem bản ghi, lời bạn nói và điểm.
export function ReflexSetResult({ bank, outcomes, ready }: { bank: Bank; outcomes: Map<number, AiOutcome>; ready: boolean }) {
  const items = bank.questions.map((q, i) => ({ q, i, o: outcomes.get(q.id), r: outcomes.get(q.id)?.speaking?.result ?? undefined }))
  const s = summarize(items.flatMap((x) => (x.r ? [x.r] : [])))
  const done = items.filter((x) => x.o?.session.status === 'GRADED').length
  return (
    <section aria-label="Kết quả từng câu" className="flex flex-col gap-3 rounded-lg border-[1.5px] border-line bg-surface p-4 md:p-6">
      <h2 className="text-lg font-black text-ink">Kết quả phản xạ</h2>
      {ready && (
        <dl aria-label="Tổng hợp" className="grid grid-cols-2 gap-3 rounded-md bg-subtle p-3 md:grid-cols-4">
          <Stat label="Phát âm" value={s.pronunciation != null ? `${Math.round(s.pronunciation)}%` : '—'} />
          <Stat label="Trôi chảy" value={s.fluency != null ? `Band ${s.fluency.toFixed(1)}` : '—'} />
          <Stat label="Đúng ý" value={`${s.rightCount}/${done}`} />
          <Stat label="Phản xạ TB" value={s.reflexMs != null ? seconds(s.reflexMs) : '—'} />
        </dl>
      )}
      <ol className="flex flex-col">
        {items.map(({ q, i, o, r }) => {
          const skipped = !o || o.session.status === 'NOT_SUBMITTED'
          const speed = r?.reflex?.speed
          const meaning = r?.reflex?.meaning
          return (
            <li key={q.id} className="border-b border-line py-3 last:border-b-0">
              <details>
                <summary className="flex cursor-pointer flex-wrap items-center justify-between gap-2">
                  <span className="text-base font-black text-ink">Câu {i + 1} · {q.payload?.prompt ?? q.prompt}</span>
                  <span className="flex gap-2">
                    {skipped && ready && <span className={`${chip} ${chipTone.plain}`}>Bỏ qua</span>}
                    {o?.session.status === 'FAILED' && ready && <span className={`${chip} bg-muted text-ink-secondary`}>{o.session.reason === 'UNCLEAR' ? 'Không chấm' : 'Chưa chấm được'}</span>}
                    {speed && <span className={`${chip} ${chipTone.plain}`}>{SPEED_LABEL[speed]}</span>}
                    {meaning && <span className={`${chip} ${meaning === 'RIGHT' ? 'bg-success-bg text-success-fg' : 'bg-muted text-ink-secondary'}`}>{MEANING_LABEL[meaning]}</span>}
                  </span>
                </summary>
                {r && (
                  <div className="mt-2 flex flex-col gap-2 text-sm font-semibold text-ink-secondary">
                    {o?.speaking?.audioUrl && <audio aria-label={`Bản ghi câu ${i + 1}`} controls src={o.speaking.audioUrl} className="w-full" />}
                    {r.transcript && <p>Bạn nói: <span className="text-ink">{r.transcript}</span></p>}
                    <p>
                      {r.pronunciationScore != null && `Phát âm ${Math.round(r.pronunciationScore * 100)}%`}
                      {r.fluency && ` · Trôi chảy Band ${r.fluency.band.toFixed(1)}`}
                      {r.reflex?.ms != null && ` · Bắt đầu nói sau ${seconds(r.reflex.ms)}`}
                    </p>
                    {r.reflex?.meaningNote && <p>{r.reflex.meaningNote}</p>}
                  </div>
                )}
              </details>
            </li>
          )
        })}
      </ol>
    </section>
  )
}
