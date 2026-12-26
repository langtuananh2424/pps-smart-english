import { useState } from 'react'
import { Button, Select } from '../../../../components/staff'
import { levelLabel } from '../../../placement/labels'
import { CEFR_LEVELS } from '../../../placement/types'
import { Loading, RetryError } from '../../ui'
import { Block, labelCls } from '../staffForm'
import { examApi, useCourses, useExamWrite, useLevelCourses, type Course, type LevelCourse } from './api'
import { ErrorText } from './ui'

function Editor({ initial, courses }: { initial: LevelCourse[]; courses: Course[] }) {
  const [rows, setRows] = useState(() => CEFR_LEVELS.map((level) => initial.find((r) => r.level === level) ?? { level, courseId: null, courseTitle: null }))
  const save = useExamWrite(examApi.putLevelCourses)
  const published = courses.filter((c) => c.status === 'PUBLISHED')
  return (
    <fieldset disabled={save.isPending} className="flex min-w-0 flex-col gap-3">
      {rows.map((row) => (
        <label key={row.level} className="flex flex-col gap-1.5 sm:flex-row sm:items-center">
          <span className={`${labelCls} sm:w-20 sm:shrink-0`}>{levelLabel(row.level)}</span>
          <Select className="min-w-0 flex-1" value={row.courseId ?? ''} onChange={(e) => {
            const course = published.find((c) => String(c.id) === e.target.value)
            save.reset()
            setRows(rows.map((r) => r === row ? { ...r, courseId: course?.id ?? null, courseTitle: course?.title ?? null } : r))
          }}>
            <option value="">Không gợi ý</option>
            {row.courseId != null && !published.some((c) => c.id === row.courseId) && (
              <option value={row.courseId} disabled>{row.courseTitle ?? 'Khóa đã chọn'}</option>
            )}
            {published.map((c) => <option key={c.id} value={c.id}>{c.title}</option>)}
          </Select>
        </label>
      ))}
      <ErrorText error={save.error} />
      {save.isSuccess && <p role="status" className="font-bold text-brand-strong">Đã lưu khóa gợi ý.</p>}
      <Button variant="primary" disabled={save.isPending} onClick={() => save.mutate(rows.map(({ level, courseId }) => ({ level, courseId })), { onSuccess: setRows })} className="self-start">Lưu khóa gợi ý</Button>
    </fieldset>
  )
}

export function LevelCourses() {
  const mappings = useLevelCourses()
  const courses = useCourses()
  return (
    <Block title="Khóa gợi ý theo trình độ CEFR">
      {mappings.isPending || courses.isPending ? <Loading />
        : mappings.isError ? <RetryError error={mappings.error} onRetry={() => mappings.refetch()} />
        : courses.isError ? <RetryError error={courses.error} onRetry={() => courses.refetch()} />
        : <Editor initial={mappings.data} courses={courses.data} />}
    </Block>
  )
}
