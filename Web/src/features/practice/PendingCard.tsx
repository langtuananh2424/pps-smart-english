import { Link } from 'react-router'
import { CamMascot } from '../gamification/cam/CamMascot'
import { chip } from '../lectures/ui'
import { pillPrimary } from './questions/ui'
import { ResultCamBubble } from './ResultCamBubble'
import { useBackTo } from './useBackTo'

interface Props {
  title: string
  pending: number
  total: number // số câu đã gửi chấm
  gaveUp: boolean
  onReload: () => void
  notice?: React.ReactNode
}

// Màn "Đã nộp · Chờ chấm" (Figma 608-17733): còn câu Viết/Nói chưa chốt thì chưa có điểm (D-147).
export function PendingCard({ title, pending, total, gaveUp, onReload, notice }: Props) {
  const all = Math.max(total, pending)
  const back = useBackTo()
  return (
    <div className="flex flex-1 flex-col bg-page px-4 py-4">
      <main className="mx-auto flex w-full max-w-[900px] flex-col gap-[18px]">
        <header className="flex items-center gap-3">
          <Link to={back.to} aria-label={back.label} className="grid size-12 shrink-0 place-items-center rounded-md border-[1.5px] border-line bg-surface text-[28px] font-black leading-5 text-brand-strong">
            ‹
          </Link>
          <div>
            <p className="text-[13px] font-extrabold leading-[18px] text-brand-strong">BÀI TẬP</p>
            <h1 className="text-2xl font-black leading-[30px] text-ink md:text-[30px] md:leading-[38px]">Đã nộp · Chờ chấm</h1>
            <p className="sr-only">{title}</p>
          </div>
        </header>
        <section aria-label="Điểm" className="flex flex-col items-center gap-2.5 py-10 text-center">
          <div className="size-[120px]"><CamMascot mood="thinking" /></div>
          <h2 className="text-2xl font-black text-ink">Bạn đã nộp bài!</h2>
          {gaveUp ? (
            <p className="max-w-[540px] text-base font-semibold text-ink-secondary">
              Chấm chưa xong.{' '}
              <button type="button" onClick={onReload} className="font-black text-brand-strong underline">Tải lại</button>
            </p>
          ) : (
            <p role="status" className="max-w-[540px] text-base font-semibold text-ink-secondary">
              Cam đang chấm {pending} câu. Điểm và kết quả Đạt/Chưa đạt sẽ hiện khi chấm xong.
            </p>
          )}
          <div className="flex gap-2">
            <span className={`${chip} bg-success-bg text-success-fg`}>✓ Đã nộp</span>
            <span className={`${chip} bg-muted text-ink`}>Đang chấm {all - pending}/{all}</span>
          </div>
          {notice}
        </section>
        <div className="sticky bottom-[var(--tab-h,0px)] z-20 flex justify-center bg-page px-4 pb-4 pt-2">
          <Link to={back.to} className={`${pillPrimary} w-full md:w-[332px]`}>{back.from ? 'Quay lại →' : 'Về danh mục →'}</Link>
        </div>
      </main>
      <ResultCamBubble mood="thinking" message="Có kết quả mình sẽ báo bạn nhé!" />
    </div>
  )
}
