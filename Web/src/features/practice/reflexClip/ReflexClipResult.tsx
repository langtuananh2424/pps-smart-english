import { useQuery } from '@tanstack/react-query'
import { chip, chipTone } from '../../lectures/ui'
import { MEANING_LABEL, seconds, SPEED_LABEL } from '../speakingReflex/labels'
import type { AiOutcome } from '../useAiOutcomes'
import { clipKey, fetchClip } from './api'

const avg = (xs: number[]) => (xs.length ? Math.round(xs.reduce((a, b) => a + b, 0) / xs.length) : null)
const pct = (n: number | null) => (n == null ? '—' : `${n}%`)

const Stat = ({ label, value }: { label: string; value: string }) => (
  <div className="flex flex-col"><dt className="text-xs font-extrabold text-ink-secondary">{label}</dt><dd className="text-lg font-black text-ink">{value}</dd></div>
)

// Kết quả Clip phản xạ (D-248, spec mục 6): GV, DM, phát âm trung bình; từng câu có câu đã viết, bản ghi, lời bạn nói, đúng ý, phản xạ.
export function ReflexClipResult({ attemptId, outcomes, ready }: { attemptId: number; outcomes: Map<number, AiOutcome>; ready: boolean }) {
  const view = useQuery({ queryKey: clipKey(attemptId), queryFn: () => fetchClip(attemptId), retry: false })
  const qs = view.data?.questions ?? []
  const rs = qs.map((q) => outcomes.get(q.questionId)?.speaking?.result ?? undefined)
  const gv = avg(rs.flatMap((r) => (r?.reflex?.gv != null ? [r.reflex.gv] : [])))
  const dm = avg(rs.flatMap((r) => (r?.reflex?.dm != null ? [r.reflex.dm] : [])))
  const p = avg(rs.flatMap((r) => (r?.pronunciationScore != null ? [r.pronunciationScore * 100] : [])))
  const ms = rs.flatMap((r) => (r?.reflex?.ms != null ? [r.reflex.ms] : []))
  return (
    <section aria-label="Kết quả từng câu" className="flex flex-col gap-3 rounded-lg border-[1.5px] border-line bg-surface p-4 md:p-6">
      <h2 className="text-lg font-black text-ink">Kết quả Clip phản xạ</h2>
      {ready && (
        <dl aria-label="Tổng hợp" className="grid grid-cols-2 gap-3 rounded-md bg-subtle p-3 md:grid-cols-4">
          <Stat label="Ngữ pháp, từ vựng" value={pct(gv)} />
          <Stat label="Mạch lạc" value={pct(dm)} />
          <Stat label="Phát âm" value={pct(p)} />
          <Stat label="Phản xạ TB" value={ms.length ? seconds(ms.reduce((a, b) => a + b, 0) / ms.length) : '—'} />
        </dl>
      )}
      <ol className="flex flex-col">
        {qs.map((q, i) => {
          const o = outcomes.get(q.questionId)
          const r = rs[i]
          const meaning = r?.reflex?.meaning
          const speed = r?.reflex?.speed
          return (
            <li key={q.questionId} className="border-b border-line py-3 last:border-b-0">
              <details>
                <summary className="flex cursor-pointer flex-wrap items-center justify-between gap-2">
                  <span className="text-base font-black text-ink">Câu {i + 1} · {q.prompt}</span>
                  <span className="flex gap-2">
                    {ready && (!o || o.session.status === 'NOT_SUBMITTED') && <span className={`${chip} ${chipTone.plain}`}>Chưa nói</span>}
                    {ready && o?.session.status === 'FAILED' && <span className={`${chip} bg-muted text-ink-secondary`}>{o.session.reason === 'UNCLEAR' ? 'Không nghe rõ' : 'Chưa chấm được'}</span>}
                    {speed && <span className={`${chip} ${chipTone.plain}`}>{SPEED_LABEL[speed]}</span>}
                    {meaning && <span className={`${chip} ${meaning === 'RIGHT' ? 'bg-success-bg text-success-fg' : 'bg-muted text-ink-secondary'}`}>{MEANING_LABEL[meaning]}</span>}
                  </span>
                </summary>
                <div className="mt-2 flex flex-col gap-2 text-sm font-semibold text-ink-secondary">
                  {q.answer && <p>Bạn đã viết: <span className="text-ink">{q.answer}</span></p>}
                  {o?.speaking?.audioUrl && <audio aria-label={`Bản ghi câu ${i + 1}`} controls src={o.speaking.audioUrl} className="w-full" />}
                  {r?.transcript && <p>Bạn nói: <span className="text-ink">{r.transcript}</span></p>}
                  {r && (
                    <p>
                      {r.reflex?.gv != null && `Ngữ pháp, từ vựng ${r.reflex.gv}% · `}
                      {r.reflex?.dm != null && `Mạch lạc ${r.reflex.dm}% · `}
                      {r.pronunciationScore != null && `Phát âm ${Math.round(r.pronunciationScore * 100)}%`}
                      {r.reflex?.ms != null && ` · Bắt đầu nói sau ${seconds(r.reflex.ms)}`}
                    </p>
                  )}
                  {r?.reflex?.meaningNote && <p>{r.reflex.meaningNote}</p>}
                </div>
              </details>
            </li>
          )
        })}
      </ol>
    </section>
  )
}
