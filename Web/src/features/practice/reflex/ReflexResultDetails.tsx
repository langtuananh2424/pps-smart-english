// D-177: kết quả một câu Video phản xạ: Đạt/Chưa đạt và điểm từng tiêu chí (Ngữ pháp và Từ vựng, Quản lý diễn ngôn, Phát âm).
export interface ReflexCriterion { code: string; name: string; percent: number }
export interface ReflexOutcome { scorePercent: number | null; passed: boolean; exhausted: boolean; criteria: ReflexCriterion[] }

export const reflexVerdict = (o: ReflexOutcome) => (o.passed ? 'Đạt' : o.exhausted ? 'Chưa đạt, hết lượt' : 'Chưa đạt')

export function ReflexResultDetails({ outcome }: { outcome: ReflexOutcome }) {
  const tone = outcome.passed ? 'bg-success-bg text-success-fg' : 'bg-danger-bg text-danger-fg'
  return (
    <section aria-label="Kết quả câu video" className="flex flex-col gap-2">
      <p className="flex flex-wrap items-center gap-2">
        <span className={`rounded-full px-3 py-1 text-xs font-extrabold ${tone}`}>{reflexVerdict(outcome)}</span>
        {outcome.scorePercent != null && <span className="text-sm font-extrabold text-ink">{outcome.scorePercent}%</span>}
      </p>
      {outcome.criteria.length > 0 && (
        <ul className="flex flex-col gap-1.5">
          {outcome.criteria.map((c) => (
            <li key={c.code} className="flex justify-between rounded-md bg-subtle px-3 py-2 text-sm font-extrabold text-ink">
              <span>{c.code} · {c.name}</span>
              <span>{c.percent}%</span>
            </li>
          ))}
        </ul>
      )}
    </section>
  )
}
