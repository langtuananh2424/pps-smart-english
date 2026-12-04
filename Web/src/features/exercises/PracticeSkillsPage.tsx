import { Link, useParams } from 'react-router'
import topicArt from '../../assets/exercises/practice-topic.webp'
import { BlockError, Skeleton } from '../home/BlockState'
import { useMyCourses, useQuota } from '../home/api'
import { skillMeta } from '../lectures/skills'
import { btnNeutral, chip } from '../lectures/ui'
import { useExerciseStats } from './api'
import { CamCard } from './CamCard'
import { quotaPeriod } from './format'
import { usePracticeSets } from './practiceSets/api'
import { isCamGraded, PRACTICE_SKILLS, skillDesc, skillIcon } from './practiceSets/skills'

// Tầng 1 của Luyện tập: kỹ năng dựng từ các đề luyện tập của khóa (D-187/D-188).
export function PracticeSkillsPage() {
  const courseId = Number(useParams().courseId)
  const courses = useMyCourses()
  const stats = useExerciseStats(courseId)
  const sets = usePracticeSets(courseId)
  const quota = useQuota()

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

  const present = PRACTICE_SKILLS.filter(([k]) => sets.data?.some((s) => s.skill === k))
  const q = quota.data?.courses.find((c) => c.courseId === courseId)

  return (
    <div className="flex flex-col gap-5 lg:gap-6">
      <header className="flex flex-col gap-2 sm:flex-row sm:items-end sm:justify-between">
        <div>
          <nav aria-label="Điều hướng" className="mb-1 flex flex-wrap items-center gap-1.5 text-sm font-extrabold text-ink-secondary">
            <Link to="/bai-tap" className="text-brand-strong hover:underline">
              Bài tập
            </Link>
            <span aria-hidden="true">/</span>
            {course && <span>{course.title}</span>}
            {course && <span aria-hidden="true">/</span>}
            <span className="text-ink">Luyện tập</span>
          </nav>
          <h1 className="text-2xl font-black leading-[30px] text-ink lg:text-[30px] lg:leading-[38px]">Chọn dạng luyện tập</h1>
          <p className="mt-1 text-sm font-semibold text-ink-secondary lg:text-[15px]">
            Chọn kỹ năng hoặc chủ đề bạn muốn rèn luyện thêm.
          </p>
        </div>
        {q && (
          <span className="self-start rounded-full border border-line bg-surface px-3.5 py-1.5 text-xs font-extrabold text-ink-secondary">
            Lượt chấm AI: <strong className="text-brand-strong">{q.remaining}/{q.quota}</strong> {quotaPeriod[q.period] ?? ''}
          </span>
        )}
      </header>

      {sets.isError ? (
        <BlockError onRetry={() => sets.refetch()} />
      ) : sets.isPending ? (
        <div className="grid gap-4 md:grid-cols-3">
          <Skeleton className="h-44" />
          <Skeleton className="h-44" />
          <Skeleton className="h-44" />
        </div>
      ) : (
        <>
          <CamCard weakest={stats.data?.weakest ?? null} />
          {!present.length && <p className="font-bold text-ink-secondary">Chưa có đề luyện tập cho khóa này.</p>}

          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
            {present.map(([key, label]) => {
              const items = sets.data.filter((s) => s.skill === key)
              const done = items.filter((s) => s.my.attempts > 0).length
              const meta = skillMeta[skillIcon[key]]
              const isAi = isCamGraded(key)

              return (
                <Link
                  key={key}
                  to={`/bai-tap/khoa/${courseId}/luyen-tap/${key.toLowerCase()}`}
                  className="card-interactive group flex flex-col gap-3 rounded-[20px] border-[1.5px] border-line bg-surface p-5 shadow-edge-card"
                >
                  <div className="flex items-center justify-between gap-2">
                    <span className={`grid size-11 place-items-center rounded-sm ${meta.bg}`}>
                      <img src={meta.icon} alt="" width={22} height={22} />
                    </span>
                    <div className="flex flex-wrap gap-1.5">
                      {isAi && <span className={`${chip} bg-[#eaf1f4] font-black text-[#203c4b]`}>✦ Cam chấm</span>}
                      <span className={`${chip} bg-muted font-black text-ink-secondary`}>{items.length} đề</span>
                    </div>
                  </div>
                  <div className="flex items-center justify-between gap-2">
                    <h2 className="text-xl font-black text-ink group-hover:text-brand-strong">{label}</h2>
                    <span aria-hidden="true" className="text-lg font-black text-brand-strong transition-transform duration-200 group-hover:translate-x-1">
                      →
                    </span>
                  </div>
                  <p className="flex-1 text-sm font-semibold leading-5 text-ink-secondary">{skillDesc[key]}</p>
                  <p className="border-t border-line pt-2.5 text-xs font-extrabold text-ink-secondary">
                    Đã làm {done}/{items.length} đề
                  </p>
                </Link>
              )
            })}

            {/* Thẻ Luyện theo chủ đề (Topic) */}
            <Link
              to={`/bai-tap/khoa/${courseId}/luyen-them`}
              className="card-interactive group flex flex-col gap-3 rounded-[20px] border-[1.5px] border-line bg-surface p-5 shadow-edge-card"
            >
              <div className="flex items-center justify-between gap-2">
                <div className="h-11 w-20 overflow-hidden rounded-sm bg-brand-soft">
                  <img src={topicArt} alt="" className="h-full w-full object-cover" />
                </div>
                <span className={`${chip} bg-brand-soft font-black text-brand-strong`}>Chủ đề</span>
              </div>
              <div className="flex items-center justify-between gap-2">
                <h2 className="text-xl font-black text-ink group-hover:text-brand-strong">Luyện theo Topic</h2>
                <span aria-hidden="true" className="text-lg font-black text-brand-strong transition-transform duration-200 group-hover:translate-x-1">
                  →
                </span>
              </div>
              <p className="flex-1 text-sm font-semibold leading-5 text-ink-secondary">
                Ôn lại Level và chủ đề cũ, hoặc thử sức Level mới, khó hơn.
              </p>
            </Link>
          </div>
        </>
      )}
    </div>
  )
}
