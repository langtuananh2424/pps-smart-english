import type { ReactNode } from 'react'
import { Link } from 'react-router'

// Hub Bài tập nhớ khóa đang chọn qua ?khoa= để nút quay lại không nhảy về khóa đầu danh sách.
export const hubPath = (courseId: number) => `/bai-tap?khoa=${courseId}`

interface Props {
  courseId: number
  back: { to: string; label: string } // trang cha trực tiếp
  crumbs: (string | { to: string; label: string })[] // sau "Bài tập"
  title: ReactNode
  desc?: ReactNode
  children?: ReactNode // cột phải (ô tìm kiếm, lượt chấm...)
}

// Đầu trang chung các màn con của Bài tập: breadcrumb + nút quay lại về trang cha + tiêu đề.
export function ExerciseHead({ courseId, back, crumbs, title, desc, children }: Props) {
  return (
    <header className="flex flex-col gap-3 lg:flex-row lg:items-end lg:justify-between">
      <div className="min-w-0">
        <nav aria-label="Điều hướng" className="mb-2 flex flex-wrap items-center gap-1.5 text-sm font-extrabold text-ink-secondary">
          <Link to={hubPath(courseId)} className="text-brand-strong hover:underline">
            Bài tập
          </Link>
          {crumbs.map((c, i) => (
            <span key={i} className="contents">
              <span aria-hidden="true">/</span>
              {typeof c === 'string' ? (
                <span className={i === crumbs.length - 1 ? 'text-ink' : ''}>{c}</span>
              ) : (
                <Link to={c.to} className="text-brand-strong hover:underline">{c.label}</Link>
              )}
            </span>
          ))}
        </nav>
        <div className="flex items-center gap-3">
          <Link
            to={back.to}
            aria-label={`Quay lại ${back.label}`}
            title={`Quay lại ${back.label}`}
            className="grid size-12 shrink-0 md:size-10 place-items-center rounded-full border-[1.5px] border-line-input bg-surface text-brand-strong shadow-edge-neutral transition-transform hover:-translate-x-0.5"
          >
            <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.6" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
              <path d="M15 18l-6-6 6-6" />
            </svg>
          </Link>
          <h1 className="min-w-0 text-2xl font-black leading-[30px] text-ink lg:text-[30px] lg:leading-[38px]">{title}</h1>
        </div>
        {desc && <div className="mt-1.5 text-sm font-semibold text-ink-secondary lg:text-[15px]">{desc}</div>}
      </div>
      {children}
    </header>
  )
}
