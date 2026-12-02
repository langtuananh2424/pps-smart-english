import type { CourseTree } from '../questions/types'

// Chủ đề gom theo Khóa › Cấp độ; chưa chọn khóa thì khóa ô.
export function TopicPicker({ courses, trees, value, onChange }: { courses: { id: number; title: string }[]; trees: Map<number, CourseTree | undefined>; value: number[]; onChange: (v: number[]) => void }) {
  if (!courses.length) return <p className="text-sm font-semibold text-ink-secondary" aria-disabled="true">Chọn khóa học trước để hiện danh sách chủ đề.</p>
  const toggle = (id: number) => onChange(value.includes(id) ? value.filter((x) => x !== id) : [...value, id])
  return (
    <div className="flex flex-col gap-3">
      {courses.map((c) => (
        <fieldset key={c.id} className="flex flex-col gap-1.5 rounded-md border border-line-brand p-3">
          <legend className="px-1 text-sm font-black text-ink">{c.title}</legend>
          {!trees.get(c.id) && <p className="text-sm font-semibold text-ink-secondary">Đang tải chủ đề…</p>}
          {trees.get(c.id)?.levels.map((l) => (
            <div key={l.level.id} className="flex flex-col gap-1">
              <p className="text-sm font-extrabold text-ink-secondary">{l.level.title}</p>
              {l.topics.map((t) => (
                <label key={t.topic.id} className="flex min-h-9 items-center gap-2 pl-3 font-semibold text-ink">
                  <input type="checkbox" checked={value.includes(t.topic.id)} onChange={() => toggle(t.topic.id)} />
                  {t.topic.title}
                </label>
              ))}
            </div>
          ))}
        </fieldset>
      ))}
    </div>
  )
}
