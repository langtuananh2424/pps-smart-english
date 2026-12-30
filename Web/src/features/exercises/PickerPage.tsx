import { DropdownSelect } from '../../components/DropdownSelect'
import { useState } from 'react'
import { Link, useSearchParams } from 'react-router'
import hubAssigned from '../../assets/exercises/hub-assigned.webp'
import hubExam from '../../assets/exercises/hub-exam.webp'
import hubPractice from '../../assets/exercises/hub-practice.webp'
import heroLectures from '../../assets/lectures/hero-writing.webp'
import { MobileHeader } from '../../components/MobileHeader'
import { useCatalogDetail } from '../lectures/api'
import { useMyCourses } from '../home/api'
import { BlockError, Skeleton } from '../home/BlockState'
import { courseAccuracy, percent } from './format'

interface HubCard {
  title: string
  badge: string
  badgeCls: string
  img: string
  desc: string
  to: string
}

// FR-EX-04 / Hub 3 mục: Bài tập được giao, Luyện tập, Kiểm tra (Figma 08A).
export function ExercisePickerPage() {
  const q = useMyCourses()
  const [params] = useSearchParams()
  const [pickedId, setPickedId] = useState<number | null>(() => Number(params.get('khoa')) || null) // trang con quay về giữ đúng khóa
  const courses = q.data ?? []
  const activeCourses = courses.filter((c) => c.status === 'ACTIVE')
  const selectable = activeCourses.length ? activeCourses : courses
  const current = selectable.find((c) => c.courseId === pickedId) ?? selectable[0]
  const catalog = useCatalogDetail(current?.slug, !!current)

  if (q.isPending) {
    return (
      <div className="flex flex-col gap-4 lg:gap-6">
        <Skeleton className="h-12 w-48" />
        <div className="mx-auto grid w-full max-w-[960px] gap-6 md:grid-cols-3">
          <Skeleton className="h-80" />
          <Skeleton className="h-80" />
          <Skeleton className="h-80" />
        </div>
      </div>
    )
  }
  if (q.isError) return <BlockError onRetry={() => q.refetch()} />

  if (selectable.length === 0 || !current) {
    return (
      <div className="flex flex-col gap-4 lg:gap-6">
        <MobileHeader title="Bài tập" subtitle="Chọn hình thức học phù hợp với bạn." />
        <section className="flex flex-col items-start gap-3 rounded-lg border border-line bg-surface p-6 shadow-edge-card">
          <h2 className="text-lg font-black text-ink">Chưa có khóa học</h2>
          <p className="text-sm font-semibold text-ink-secondary">Đăng ký một khóa học để bắt đầu làm bài tập và kiểm tra.</p>
          <Link to="/khoa-hoc" className="inline-flex min-h-11 items-center rounded-[14px] bg-brand px-4 py-2 text-sm font-extrabold text-white shadow-edge-primary">
            Xem khóa học →
          </Link>
        </section>
      </div>
    )
  }

  const acc = courseAccuracy(current.answeredQuestions, current.correctQuestions)
  const pct = current.totalLessons > 0 ? Math.round((current.completedLessons / current.totalLessons) * 100) : 0
  const hasLms = catalog.data?.deliveryMode === 'CLASS_BASED'

  const cards: HubCard[] = [
    ...(hasLms
      ? [
          {
            title: 'Bài được giao',
            badge: 'Theo lớp học',
            badgeCls: 'bg-brand-soft text-brand-strong',
            img: hubAssigned,
            desc: 'Hoàn thành bài tập giáo viên giao theo lớp và hạn nộp.',
            to: '/bai-giao',
          },
        ]
      : []),
    {
      title: 'Ôn theo bài',
      badge: 'Theo bài giảng',
      badgeCls: 'bg-reward-bg text-reward-fg',
      img: heroLectures,
      desc: 'Làm bài thực hành ngay sau mỗi video bài giảng.',
      to: `/bai-tap/khoa/${current.courseId}/on-theo-bai`,
    },
    {
      title: 'Luyện tập',
      badge: acc != null ? `Độ chính xác · ${percent(acc)}` : 'Kỹ năng & Chuyên đề',
      badgeCls: 'bg-success-bg text-success-fg',
      img: hubPractice,
      desc: 'Rèn thêm Từ vựng, Ngữ pháp, 4 kỹ năng và luyện theo chủ đề.',
      to: `/bai-tap/khoa/${current.courseId}/luyen-tap`,
    },
    {
      title: 'Kiểm tra',
      badge: `Tiến độ ${pct}%`,
      badgeCls: 'bg-[#f3e8ff] text-[#6b21a8]',
      img: hubExam,
      desc: 'Kiểm tra đầu vào, kiểm tra chương và bài thi cuối khóa.',
      to: `/bai-tap/khoa/${current.courseId}/kiem-tra`,
    },
  ]

  const courseControl = selectable.length > 1 ? (
    <label
      data-dropdown-anchor="pill"
      className="inline-flex max-w-[58vw] cursor-pointer items-center gap-2 rounded-[10px] border border-line bg-surface px-3 text-sm font-extrabold text-ink focus-within:border-brand"
      onMouseDown={(e) => { if (e.button === 0) e.preventDefault() }}
    >
      <span className="hidden text-ink-muted sm:inline">Khóa:</span>
      <DropdownSelect
        aria-label="Chọn khóa học"
        value={current.courseId}
        onChange={(e) => setPickedId(Number(e.target.value))}
        className="min-w-0 cursor-pointer truncate bg-transparent py-3 text-base font-extrabold md:py-1.5 md:text-sm text-brand-strong outline-none"
      >
        {selectable.map((c) => (
          <option key={c.courseId} value={c.courseId}>
            {c.title}
          </option>
        ))}
      </DropdownSelect>
    </label>
  ) : (
    <span className="inline-flex items-center rounded-full border border-line bg-brand-soft px-3 py-1.5 text-xs font-extrabold text-brand-strong lg:text-sm">
      {current.title}
    </span>
  )

  return (
    <div className="flex min-h-[calc(100dvh-140px)] flex-col gap-4 pb-8 lg:gap-6">
      <MobileHeader
        title="Bài tập"
        subtitle={`Chọn hình thức học phù hợp với bạn · Đang chọn khóa ${current.title}`}
        right={courseControl}
      />
      <div
        className={`my-auto mx-auto grid w-full gap-5 md:gap-6 ${
          hasLms ? 'max-w-[1160px] md:grid-cols-2 lg:grid-cols-4' : 'max-w-[980px] md:grid-cols-3'
        }`}
      >
        {cards.map((c) => (
          <Link
            key={c.title}
            to={c.to}
            className="card-interactive group flex flex-col gap-3.5 rounded-[20px] border-[1.5px] border-line bg-surface p-4 shadow-edge-card"
          >
            <div className="aspect-video w-full overflow-hidden rounded-[14px] bg-subtle">
              <img src={c.img} alt={c.title} className="h-full w-full object-cover transition-transform duration-300 group-hover:scale-[1.03]" />
            </div>
            <span className={`self-start rounded-full px-2.5 py-1 text-xs font-extrabold ${c.badgeCls}`}>
              {c.badge}
            </span>
            <div className="flex items-center justify-between gap-2">
              <h2 className="text-xl font-black leading-6 text-ink group-hover:text-brand-strong">{c.title}</h2>
              <span aria-hidden="true" className="text-lg font-black text-brand-strong transition-transform duration-200 group-hover:translate-x-1">
                →
              </span>
            </div>
            <p className="flex-1 text-sm font-semibold leading-5 text-ink-secondary">{c.desc}</p>
          </Link>
        ))}
      </div>
    </div>
  )
}
