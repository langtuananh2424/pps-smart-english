import { WriteError } from '../../ui'
import { cmsWrites, useCmsWrite, type LessonView } from '../api'

// Một bài là video hoặc theo bước; chỉ đổi được khi còn nháp.
export function PresentationField({ lesson }: { lesson: LessonView }) {
  const patch = useCmsWrite((presentation: string) => cmsWrites.patch('lessons', lesson.id, { presentation }))
  const current = lesson.presentation ?? 'VIDEO'
  const locked = lesson.status === 'PUBLISHED'
  return (
    <fieldset disabled={locked || patch.isPending} className="flex flex-wrap items-center gap-4">
      <legend className="sr-only">Cách trình bày</legend>
      {([['VIDEO', 'Video'], ['STEPS', 'Theo bước']] as const).map(([value, label]) => (
        <label key={value} className="flex min-h-11 items-center gap-2 text-[13px] font-bold text-ink md:min-h-9">
          <input type="radio" name="presentation" checked={current === value} onChange={() => patch.mutate(value)} className="size-5" />
          {label}
        </label>
      ))}
      {locked && <span className="text-xs font-semibold text-ink-secondary">Hủy xuất bản để đổi.</span>}
      {patch.isError && <WriteError error={patch.error} onRetry={() => patch.reset()} />}
    </fieldset>
  )
}
