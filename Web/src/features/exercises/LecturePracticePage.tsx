import { useState } from 'react'
import { ExerciseHead, hubPath } from './ExerciseHead'
import { Link, useParams } from 'react-router'
import searchIcon from '../../assets/lectures/search.svg'
import { BlockError, Skeleton } from '../home/BlockState'
import { useMyCourses, useRoadmap } from '../home/api'
import { btnNeutral } from '../lectures/ui'
import { LectureList } from './LectureList'

// Ôn theo bài giảng của một khóa: tách riêng khỏi Luyện tập tự do.
export function LecturePracticePage() {
  const courseId = Number(useParams().courseId)
  const courses = useMyCourses()
  const roadmap = useRoadmap(courseId)
  const [query, setQuery] = useState('')

  const course = courses.data?.find((c) => c.courseId === courseId)
  if (courses.isSuccess && !course) {
    return (
      <div className="flex flex-col items-start gap-3">
        <h1 className="text-2xl font-black text-ink">Bạn chưa có khóa học này</h1>
        <Link to="/bai-tap" className={btnNeutral}>
          Chọn khóa khác
        </Link>
      </div>
    )
  }

  return (
    <div className="flex flex-col gap-5 lg:gap-6">
      <ExerciseHead
        courseId={courseId}
        back={{ to: hubPath(courseId), label: 'Bài tập' }}
        crumbs={[...(course ? [course.title] : []), 'Ôn theo bài']}
        title="Ôn theo bài"
      >
        <label className="flex min-h-11 items-center gap-2 rounded-sm border-2 border-line bg-surface focus-within:border-brand px-3.5 lg:w-64">
          <img src={searchIcon} alt="" width={18} height={18} />
          <input
            type="search"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Tìm bài giảng..."
            aria-label="Tìm bài giảng"
            className="min-w-0 flex-1 bg-transparent font-bold text-ink outline-none placeholder:text-ink-muted"
          />
        </label>
      </ExerciseHead>

      {roadmap.isError ? (
        <BlockError onRetry={() => roadmap.refetch()} />
      ) : roadmap.isPending ? (
        <div className="grid gap-3 md:grid-cols-2">
          <Skeleton className="h-24" />
          <Skeleton className="h-24" />
        </div>
      ) : (
        <>
          <LectureList roadmap={roadmap.data} query={query} />
          {!roadmap.data.levels.some((l) => l.topics.some((t) => t.banks.length > 0)) && (
            <section className="flex flex-col items-start gap-3 rounded-lg border border-line bg-surface p-6 shadow-edge-card">
              <h2 className="text-lg font-black text-ink">Chưa có bài tập kèm bài giảng</h2>
              <p className="text-sm font-semibold text-ink-secondary">Khóa học này chưa có bài thực hành gắn theo từng video.</p>
              <Link to={`/bai-tap/khoa/${courseId}/luyen-tap`} className={btnNeutral}>
                Chuyển sang Luyện tập →
              </Link>
            </section>
          )}
        </>
      )}
    </div>
  )
}
