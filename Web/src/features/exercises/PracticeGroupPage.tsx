import { useState } from 'react'
import { Link, useParams } from 'react-router'
import aiQuota from '../../assets/exercises/ai-quota.svg'
import searchIcon from '../../assets/lectures/search.svg'
import { fold } from '../courses/format'
import { BlockError, Skeleton } from '../home/BlockState'
import { useMyCourses, useQuota } from '../home/api'
import { btnNeutral } from '../lectures/ui'
import { useExerciseStats } from './api'
import { familyLabel, familyOf, labelOf, quotaPeriod, type Family } from './format'
import { TypeCard } from './TypeGroups'

type StatusFilter = 'ALL' | 'TODO' | 'DONE'

// Tầng 2 của Luyện tập: danh sách dạng bài thuộc một kỹ năng cụ thể.
export function PracticeGroupPage() {
  const params = useParams()
  const courseId = Number(params.courseId)
  const rawFamily = (params.family ?? '').toUpperCase() as Family
  const validFamily = rawFamily in familyLabel ? rawFamily : null

  const courses = useMyCourses()
  const stats = useExerciseStats(courseId)
  const quota = useQuota()
  const [query, setQuery] = useState('')
  const [status, setStatus] = useState<StatusFilter>('ALL')

  const course = courses.data?.find((c) => c.courseId === courseId)
  if (!validFamily) {
    return (
      <div className="flex flex-col items-start gap-3">
        <h1 className="text-2xl font-black text-ink">Không tìm thấy nhóm luyện tập</h1>
        <Link to={`/bai-tap/khoa/${courseId}/luyen-tap`} className={btnNeutral}>
          ← Chọn dạng luyện tập
        </Link>
      </div>
    )
  }

  const q = quota.data?.courses.find((c) => c.courseId === courseId)
  const kw = fold(query.trim())
  const items = (stats.data?.byType ?? []).filter((t) => {
    const f = familyOf(t.type)
    const normalized = f === 'CONNECTIVE' ? 'GRAMMAR' : f
    if (normalized !== validFamily) return false
    if (kw && !fold(labelOf(t.type)).includes(kw)) return false
    if (status === 'TODO' && t.answered > 0) return false
    if (status === 'DONE' && t.answered === 0) return false
    return true
  })

  return (
    <div className="flex flex-col gap-5 lg:gap-6">
      <header className="flex flex-col gap-3 lg:flex-row lg:items-end lg:justify-between">
        <div>
          <nav aria-label="Điều hướng" className="mb-1 flex flex-wrap items-center gap-1.5 text-sm font-extrabold text-ink-secondary">
            <Link to="/bai-tap" className="text-brand-strong hover:underline">
              Bài tập
            </Link>
            <span aria-hidden="true">/</span>
            <Link to={`/bai-tap/khoa/${courseId}/luyen-tap`} className="text-brand-strong hover:underline">
              Luyện tập
            </Link>
            <span aria-hidden="true">/</span>
            <span className="text-ink">{familyLabel[validFamily]}</span>
          </nav>
          <h1 className="text-2xl font-black leading-[30px] text-ink lg:text-[30px] lg:leading-[38px]">
            {familyLabel[validFamily]}
          </h1>
          {course && <p className="mt-0.5 text-sm font-semibold text-ink-secondary">{course.title}</p>}
        </div>

        <label className="flex min-h-11 items-center gap-2 rounded-sm border-2 border-line bg-surface px-3.5 lg:w-64">
          <img src={searchIcon} alt="" width={18} height={18} />
          <input
            type="search"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Tìm dạng bài..."
            aria-label="Tìm dạng bài"
            className="min-w-0 flex-1 bg-transparent font-bold text-ink outline-none placeholder:text-ink-muted"
          />
        </label>
      </header>

      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex gap-2">
          {(
            [
              ['ALL', 'Tất cả'],
              ['TODO', 'Chưa làm'],
              ['DONE', 'Đã làm'],
            ] as const
          ).map(([id, label]) => (
            <button
              key={id}
              type="button"
              aria-pressed={status === id}
              onClick={() => setStatus(id)}
              className={`min-h-10 rounded-full border-2 px-3.5 text-sm font-extrabold ${
                status === id ? 'border-brand bg-brand-soft text-brand-strong' : 'border-line bg-surface text-ink-secondary'
              }`}
            >
              {label}
            </button>
          ))}
        </div>

        {(validFamily === 'WRITING' || validFamily === 'SPEAKING') && q && (
          <p className="flex items-center gap-1.5 text-sm font-extrabold text-ink-secondary">
            <img src={aiQuota} alt="" width={16} height={16} />
            Lượt chấm: {q.remaining}/{q.quota} {quotaPeriod[q.period] ?? ''}
          </p>
        )}
      </div>

      {stats.isError ? (
        <BlockError onRetry={() => stats.refetch()} />
      ) : stats.isPending ? (
        <div className="grid gap-4 lg:grid-cols-3">
          <Skeleton className="h-40" />
          <Skeleton className="h-40" />
          <Skeleton className="h-40" />
        </div>
      ) : items.length === 0 ? (
        <p className="font-bold text-ink-secondary">Không có dạng bài nào khớp bộ lọc.</p>
      ) : (
        <div className="grid gap-2.5 lg:grid-cols-3 lg:gap-4">
          {items.map((t) => (
            <TypeCard key={t.type} t={t} weakest={stats.data.weakest?.type === t.type} />
          ))}
        </div>
      )}
    </div>
  )
}
