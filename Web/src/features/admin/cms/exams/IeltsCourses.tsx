import { Link } from 'react-router'
import { formatBand } from '../../../courses/format'
import { Loading, RetryError } from '../../ui'
import { Block } from '../staffForm'
import { useCourses, type Course } from './api'

const suggested = (courses: Course[]) =>
  courses
    .flatMap((c) => (c.status === 'PUBLISHED' && c.bandFrom != null && c.bandTo != null && !c.skills?.length ? [{ ...c, bandFrom: c.bandFrom, bandTo: c.bandTo }] : []))
    .sort((a, b) => a.bandFrom - b.bandFrom || a.id - b.id)

// FR-GOAL-03: chỉ đọc; dải band sửa ở trang cài đặt khóa.
export function IeltsCourses() {
  const q = useCourses()
  const rows = q.data ? suggested(q.data) : []
  return (
    <Block title="Khóa gợi ý theo band IELTS">
      {q.isPending ? <Loading /> : q.isError ? <RetryError error={q.error} onRetry={() => q.refetch()} />
        : rows.length === 0 ? <p className="text-[13px] text-ink-secondary">Chưa có khóa nào đặt dải band.</p>
        : (
          <>
            <ul className="flex flex-col">
              {rows.map((c) => (
                <li key={c.id}>
                  <Link to={`/quan-tri/cms/khoa-hoc/${c.id}/cau-hinh`} className="flex min-h-11 flex-wrap items-center gap-x-3 text-[13px] hover:underline">
                    <span className="text-ink-secondary">Từ {formatBand(c.bandFrom)} đến dưới {formatBand(c.bandTo)}</span>
                    <strong className="min-w-0 break-words text-brand-strong">{c.title}</strong>
                  </Link>
                </li>
              ))}
            </ul>
            <p className="text-xs text-ink-muted">Band từ đầu ra cao nhất trở lên vẫn gợi ý khóa có đầu ra cao nhất.</p>
          </>
        )}
    </Block>
  )
}
