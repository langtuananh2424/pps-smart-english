import type { ReactNode } from 'react'
import { Link } from 'react-router'
import { btnNeutral, btnPrimary } from './ui'

// Hiện sau khi xem xong; nút bài tập chỉ có khi bài có bộ bài tập (banks.lessonId).
// Unit có phần học: mục kế tiếp là bài giảng thì dùng onNextLesson thay cho bài tập.
export function FinishedCard({
  order,
  bankId,
  listHref,
  onStartBank,
  onNextLesson,
  nextText = 'Bài tiếp theo →',
  reward,
}: {
  order: number | null
  bankId: number | null
  listHref: string
  onStartBank?: (bankId: number) => void
  onNextLesson?: () => void
  nextText?: string
  reward?: ReactNode // +XP vừa nhận, nằm dưới tiêu đề
}) {
  const n = order != null ? ` Bài ${order}` : ''
  return (
    <section aria-label="Xem xong bài" className="flex flex-col gap-4 rounded-lg border-2 border-brand bg-page p-[18px] lg:flex-row lg:items-center lg:gap-6 lg:px-6 lg:py-5">
      <div className="flex min-w-0 flex-1 flex-col gap-1">
        <h2 className="text-lg font-black leading-6 text-ink">Bạn đã xem xong{n || ' bài này'}</h2>
        {reward}
        <p className="text-sm font-semibold leading-5 text-ink-secondary">
          {bankId != null
            ? 'Làm bài tập ngay để ghi nhớ kiến thức vừa học.'
            : onNextLesson
              ? 'Sang mục tiếp theo để học tiếp.'
              : 'Chọn bài tiếp theo trong danh sách để học tiếp.'}
        </p>
      </div>
      <div className="flex flex-col gap-3 lg:flex-row-reverse lg:items-center">
        {bankId != null &&
          (onStartBank ? (
            <button type="button" onClick={() => onStartBank(bankId)} className={`${btnPrimary} rounded-md lg:px-5`}>
              Làm bài tập{n} →
            </button>
          ) : (
            <Link to={`/bai-tap/${bankId}`} className={`${btnPrimary} rounded-md lg:px-5`}>
              Làm bài tập{n} →
            </Link>
          ))}
        {bankId == null && onNextLesson && (
          <button type="button" onClick={onNextLesson} className={`${btnPrimary} rounded-md lg:px-5`}>
            {nextText}
          </button>
        )}
        <Link to={listHref} className={`${btnNeutral} rounded-md`}>
          Danh sách bài
        </Link>
      </div>
    </section>
  )
}
