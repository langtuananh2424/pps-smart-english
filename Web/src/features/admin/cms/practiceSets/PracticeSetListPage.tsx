import { useState } from 'react'
import { Link } from 'react-router'
import { PRACTICE_SKILLS, skillLabel } from '../../../exercises/practiceSets/skills'
import { SetCover } from '../../../exercises/practiceSets/SetCover'
import { Loading, LoadMore, PageHead, RetryError } from '../../ui'
import { useDebounced } from '../../useDebounced'
import { useCourses } from '../questions/api'
import { smInput } from '../questions/fields'
import { CMS, pillPrimary, StatusPill } from '../ui'
import { usePracticeSetList } from './api'

// Đề luyện tập theo kỹ năng, độc lập với bài tập của bài giảng (#113).
export function PracticeSetListPage() {
  const [skill, setSkill] = useState('')
  const [courseId, setCourseId] = useState('')
  const [status, setStatus] = useState('')
  const [text, setText] = useState('')
  const q = useDebounced(text.trim())
  const courses = useCourses()
  const list = usePracticeSetList({ q, skill, courseId, status })
  const rows = list.data?.pages.flatMap((p) => p.data) ?? []
  return (
    <div className="flex flex-col gap-4">
      <PageHead title="Đề luyện tập" sub="Đề luyện theo kỹ năng, độc lập với bài tập của bài giảng." />
      <Link to={`${CMS}/luyen-tap/moi`} className={`${pillPrimary} self-start`}>
        + Tạo đề luyện tập
      </Link>
      <div className="grid gap-3 md:grid-cols-4">
        <select aria-label="Kỹ năng" value={skill} onChange={(e) => setSkill(e.target.value)} className={smInput}>
          <option value="">Kỹ năng</option>
          {PRACTICE_SKILLS.map(([k, l]) => (
            <option key={k} value={k}>
              {l}
            </option>
          ))}
        </select>
        <select aria-label="Khóa học" value={courseId} onChange={(e) => setCourseId(e.target.value)} className={smInput}>
          <option value="">Khóa học</option>
          {courses.data?.data.map((c) => (
            <option key={c.id} value={c.id}>
              {c.title}
            </option>
          ))}
        </select>
        <select aria-label="Trạng thái" value={status} onChange={(e) => setStatus(e.target.value)} className={smInput}>
          <option value="">Trạng thái</option>
          <option value="DRAFT">Nháp</option>
          <option value="PUBLISHED">Đã xuất bản</option>
        </select>
        <input aria-label="Tìm theo tên đề" placeholder="Tìm theo tên đề…" value={text} onChange={(e) => setText(e.target.value)} className={smInput} />
      </div>
      {list.isPending && <Loading />}
      {list.isError && <RetryError error={list.error} onRetry={() => list.refetch()} />}
      {list.isSuccess && rows.length === 0 && <p className="font-bold text-ink-secondary">Chưa có đề luyện tập nào.</p>}
      {rows.length > 0 && (
        <ul className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
          {rows.map((s) => (
            <li key={s.id}>
              <Link to={`${CMS}/luyen-tap/${s.id}`} className="card-interactive flex h-full flex-col gap-2 rounded-[20px] border-[1.5px] border-line bg-surface p-4 shadow-edge-card">
                <SetCover skill={s.skill} url={s.thumbnailUrl} />
                <h2 className="text-lg font-black text-ink">{s.title}</h2>
                <div className="flex flex-wrap items-center gap-2">
                  <span className="rounded-full bg-brand-soft px-2.5 py-1 text-xs font-extrabold text-brand-strong">{skillLabel(s.skill)}</span>
                  <StatusPill status={s.status} />
                </div>
                <p className="text-sm font-semibold text-ink-secondary">
                  {s.questionCount} câu · {s.topicCount} chủ đề
                </p>
              </Link>
            </li>
          ))}
        </ul>
      )}
      {list.hasNextPage && <LoadMore onClick={() => list.fetchNextPage()} busy={list.isFetchingNextPage} />}
    </div>
  )
}
