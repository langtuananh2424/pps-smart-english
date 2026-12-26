import { popBounce } from '../motionFx'
import { panel, panelTitle } from '../questions/ui'
import { useSfx } from '../sfx'
import type { Answer, Answers, GroupLayout, Question } from '../types'

type Grid = Extract<GroupLayout, { kind: 'OPTIONS' }>
// D-202: nhóm OPTIONS hiện dạng bảng chỉ khi mọi câu là MATCH Cách B ({item}); khác thì giữ dạng danh sách.
export const isGridGroup = (l: GroupLayout | null | undefined, qs: Question[]): l is Grid =>
  l?.kind === 'OPTIONS' && l.display === 'GRID' && qs.length > 0 && qs.every((q) => q.type === 'MATCH' && q.payload?.item !== undefined)

// Một hàng mỗi câu, một cột mỗi lựa chọn; bấm ô để chọn, bấm lại để bỏ. Đáp án {value} theo từng câu.
export function GridTable({ layout, questions, first, answers, disabled, onChange, onFocus }: {
  layout: Grid; questions: Question[]; first: number; answers: Answers; disabled?: boolean
  onChange: (id: number, v: Answer | undefined) => void; onFocus?: (id: number) => void
}) {
  const sfx = useSfx()
  return (
    <section aria-label={layout.title ?? 'Danh sách lựa chọn'} className={panel}>
      {layout.title && <h3 className={panelTitle}>{layout.title}</h3>}
      <div className="overflow-x-auto rounded-[12px] border border-line bg-surface">
        <table className="w-full border-separate border-spacing-0 text-left text-base text-ink">
          <thead className="bg-subtle text-sm font-extrabold">
            <tr>
              <th scope="col" className="border-b border-r border-line px-3 py-3">Câu</th>
              {layout.options.map((o) => <th key={o.id} scope="col" className="border-b border-r border-line px-3 py-3 text-center last:border-r-0"><span className="block">{o.id}</span><span className="block font-semibold">{o.text}</span></th>)}
            </tr>
          </thead>
          <tbody>
            {questions.map((q, j) => {
              const picked = answers[q.id]?.value
              return (
                <tr key={q.id} id={`ielts-q-${q.id}`} className="even:bg-page">
                  <th scope="row" className="border-r border-line px-3 py-2 font-bold">{first + j + 1}. {String(q.payload?.item ?? '')}</th>
                  {layout.options.map((o) => {
                    const active = picked === o.id
                    return (
                      <td key={o.id} className="border-r border-line px-3 py-2 text-center last:border-r-0">
                        <button
                          type="button"
                          role="radio"
                          aria-checked={active}
                          aria-label={`Câu ${first + j + 1}: ${o.id}. ${o.text}`}
                          disabled={disabled}
                          onClick={(e) => { sfx('pop'); popBounce(e.currentTarget); onFocus?.(q.id); onChange(q.id, active ? undefined : { value: o.id }) }}
                          className={`size-6 rounded-full border-2 disabled:opacity-60 ${active ? 'border-brand bg-brand' : 'border-line bg-surface hover:border-brand'}`}
                        />
                      </td>
                    )
                  })}
                </tr>
              )
            })}
          </tbody>
        </table>
      </div>
    </section>
  )
}
