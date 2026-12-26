import { createContext, useContext, useEffect, useLayoutEffect, useRef, useState, type ReactNode } from 'react'
import { createPortal } from 'react-dom'
import { SMALL, useMedia } from '../ielts/useMedia'
import { CamMascot, type CamMood } from '../gamification/cam/CamMascot'
import { FaqList, useBankFaqs } from './CamFaqs'
import { readyPracticeMotion } from './QuestionFeedback'
import type { Hint } from './types'

export const CamNoticeContext = createContext<(msg: string | null) => void>(() => {})
export const useCamNotice = () => useContext(CamNoticeContext)

// Cam nổi góc dưới (Figma 10.01); mobile có slot thì nằm trên thanh đầu bài để không che nút làm bài; phụ trách gợi ý, thông báo lỗi, giải thích kết quả và động viên.
export function CamHint({ hints, notice, openKey, closeKey, faqBankId, reveal, mood = 'idle', praise, showMascot = false, embedded = false, inline = false, slot }: {
  hints: Hint[]
  notice?: string | null
  openKey?: number
  closeKey?: number
  faqBankId?: number
  reveal?: ReactNode
  mood?: CamMood
  praise?: string | null
  showMascot?: boolean
  embedded?: boolean
  inline?: boolean // mobile nằm trong luồng trang, không nổi đè lên nút
  slot?: HTMLElement | null // chỗ trên PlayHeader cho Cam ở mobile
}) {
  const [open, setOpen] = useState(false)
  const panel = useRef<HTMLElement>(null)
  const trigger = useRef<HTMLButtonElement>(null)
  const faqs = useBankFaqs(faqBankId)
  const small = useMedia(SMALL)
  useEffect(() => {
    if (openKey) setOpen(true)
  }, [openKey])
  useEffect(() => {
    if (closeKey) setOpen(false)
  }, [closeKey])
  useLayoutEffect(() => {
    const animate = readyPracticeMotion()
    if (!open || !panel.current || !animate) return
    const playback = animate(panel.current, { opacity: [0.65, 1], transform: ['scale(0.94)', 'none'] }, { duration: 0.24, ease: 'easeOut' })
    return () => playback.cancel()
  }, [open])

  const hasContent = hints.length > 0 || !!notice || !!reveal || faqs.length > 0
  if (!hasContent && !praise && !showMascot) return null
  const inHeader = !embedded && small && !!slot
  const button = (
    <button ref={trigger} type="button" aria-expanded={open} aria-label="Hỏi Cam" onClick={() => setOpen((v) => !v)} className={`grid ${inHeader ? 'size-10' : 'size-14 md:size-[96px] md:p-1'} shrink-0 place-items-center overflow-hidden rounded-full border border-line bg-surface p-0.5 shadow-edge-card`}>
      <CamMascot mood={mood} />
    </button>
  )
  const popups = (
    <>
      {!open && praise && (
        <p role="status" className="w-max max-w-[calc(100vw-2rem)] rounded-full border border-success bg-success-bg px-3.5 py-1.5 text-sm font-black text-success-fg shadow-edge-card">
          {praise}
        </p>
      )}
      {open && (
        <section ref={panel} aria-label="Gợi ý của Cam" className={`max-h-[60dvh] w-[282px] ${inHeader ? 'origin-top-right' : 'origin-bottom-right'} overflow-y-auto rounded-[20px] border border-line bg-surface p-3.5 shadow-edge-card md:w-[326px]`}>
          <div className="flex h-11 items-center justify-between">
            <h2 className="text-[15px] font-extrabold text-brand-strong">Gợi ý của Cam</h2>
            <button type="button" aria-label="Đóng gợi ý" onClick={() => { setOpen(false); trigger.current?.focus({ preventScroll: true }) }} className="grid size-11 place-items-center rounded-[10px] bg-input text-[13px] font-extrabold text-ink">
              ×
            </button>
          </div>
          {notice && <p role="status" className="mb-2 text-sm font-extrabold text-danger-fg">{notice}</p>}
          {reveal && <div className="mb-2">{reveal}</div>}
          {hints.length > 0 && (
            <ul className="flex flex-col gap-2 text-sm font-semibold text-ink">
              {hints.map((h) => (
                <li key={h.id}>
                  {h.content}
                  {h.detail && <span className="mt-0.5 block text-ink-secondary">{h.detail}</span>}
                </li>
              ))}
            </ul>
          )}
          {!hasContent && <p className="text-sm font-semibold text-ink-secondary">Cố lên nhé! Chọn đáp án rồi bấm Kiểm tra.</p>}
          <FaqList faqs={faqs} />
        </section>
      )}
    </>
  )
  if (inHeader) return createPortal(
    <div className="relative">
      {button}
      <div className="absolute right-0 top-full z-30 mt-2 flex flex-col items-end gap-2">{popups}</div>
    </div>,
    slot!,
  )
  return (
    <>
    {/* Chừa chỗ để Cam nổi không đè đáp án cuối khi cuộn tới đáy (mobile) */}
    {!embedded && <div aria-hidden="true" className="h-20 shrink-0 md:hidden" />}
    <div className={`z-30 flex max-w-[calc(100vw-2rem)] flex-col items-end gap-2 ${inline ? 'self-end md:fixed md:bottom-5 md:right-6' : embedded ? 'fixed bottom-[calc(var(--tab-h,0px)+1rem)] right-4 md:bottom-5 md:right-6' : 'fixed bottom-[calc(var(--bar-h,180px)+1rem)] right-3 md:bottom-[calc(var(--bar-h,180px)+1.5rem)] md:right-7'}`}>
      {popups}
      {button}
    </div>
    </>
  )
}
