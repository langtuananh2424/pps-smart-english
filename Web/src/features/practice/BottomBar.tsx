import { useEffect, useLayoutEffect, useRef, useState } from 'react'
import type { SendAction } from './ai/answer'
import { pillGhost, pillNeutral, pillPrimary } from './questions/ui'

interface Props {
  count: number
  index: number
  answered: boolean[]
  checked?: (boolean | null | undefined)[] // null: chờ kiểm tra; undefined: dùng tiến độ cũ
  onGo: (i: number) => void
  onSubmit: () => void
  disabled?: boolean
  submitDisabled?: boolean // đang tải bản ghi lên: chưa cho nộp
  submitLabel?: string // Luyện ép nộp từng phần: "Nộp phần này"
  send?: SendAction | null // "Gửi chấm" của câu Viết/Nói chưa gửi
  check?: { onCheck: () => void; disabled: boolean; ready?: boolean } // câu tự chấm chưa khóa (D-150, D-163); ready: đã trả lời đủ để kiểm tra (mặc định = !disabled)
  embedded?: boolean
  inShell?: boolean // false: màn nằm ngoài AppShell (kiểm tra đầu vào) giữ thanh cố định đáy
}

// Thanh dưới (D-190): ô số câu bên trái, MỘT nút hành động bên phải. Câu tự chấm: chưa trả lời → "Bỏ qua" dạng chữ (câu cuối: "Nộp bài"),
// đã trả lời → "Kiểm tra", đã kiểm tra → "Câu tiếp"/"Nộp bài". Câu Viết/Nói: Gửi chấm kèm nút trung tính. Nhúng trong bài giảng thì nằm gọn trong section làm bài.
export function BottomBar({ count, index, answered, checked, onGo, onSubmit, disabled, submitDisabled, submitLabel = 'Nộp bài', send, check, embedded, inShell = true }: Props) {
  const last = index === count - 1
  const ready = check ? (check.ready ?? !check.disabled) : false
  // Câu tự chấm chưa trả lời: bỏ qua bằng nút chữ, nộp ở câu cuối bằng nút trung tính; câu Viết/Nói: nút trung tính cạnh Gửi chấm
  const next = check ? (last ? pillNeutral : pillGhost) : send ? pillNeutral : pillPrimary
  const list = useRef<HTMLOListElement>(null)
  const [fade, setFade] = useState({ left: false, right: false })
  const measure = () => {
    const el = list.current
    if (el) setFade({ left: el.scrollLeft > 1, right: el.scrollLeft + el.clientWidth < el.scrollWidth - 1 })
  }
  useEffect(() => {
    const el = list.current
    const li = el?.children[index] as HTMLElement | undefined
    if (!el || !li) return
    // Đưa câu đang chọn vào tầm nhìn khi dãy cuộn ngang
    if (li.offsetLeft < el.scrollLeft) el.scrollLeft = li.offsetLeft
    else if (li.offsetLeft + li.offsetWidth > el.scrollLeft + el.clientWidth) el.scrollLeft = li.offsetLeft + li.offsetWidth - el.clientWidth
    measure()
  }, [index, count])
  useEffect(() => {
    window.addEventListener('resize', measure)
    return () => window.removeEventListener('resize', measure)
  }, [])
  const bar = useRef<HTMLElement>(null)
  // --bar-h = khoảng từ mép trên thanh tới đáy màn hình, để Cam nổi đứng trên thanh (khung app có lề nên không dùng số cứng)
  useLayoutEffect(() => {
    const el = bar.current
    if (embedded || !el) return
    const root = document.documentElement.style
    const sync = () => root.setProperty('--bar-h', `${Math.max(0, window.innerHeight - el.getBoundingClientRect().top)}px`)
    sync()
    const ro = typeof ResizeObserver === 'undefined' ? null : new ResizeObserver(sync) // jsdom không có
    ro?.observe(el)
    window.addEventListener('resize', sync)
    document.addEventListener('scroll', sync, true)
    return () => {
      ro?.disconnect()
      window.removeEventListener('resize', sync)
      document.removeEventListener('scroll', sync, true)
      root.removeProperty('--bar-h')
    }
  }, [embedded])
  const edge = (on: boolean) => (on ? '#0000 0, #000 24px' : '#000 0, #000 0')
  const mask = fade.left || fade.right
    ? `linear-gradient(to right, ${edge(fade.left)}, ${fade.right ? '#000 calc(100% - 24px), #0000 100%' : '#000 100%'})`
    : undefined
  const barCls = embedded
    ? 'mt-4 flex items-center justify-between gap-2 rounded-md border border-line bg-surface px-3 py-2.5 md:gap-3 md:px-4'
    : `fixed inset-x-0 bottom-0 z-20 flex items-center justify-between gap-2 border-t border-line bg-surface px-3 pb-[calc(0.5rem+env(safe-area-inset-bottom))] pt-2 md:h-[72px] md:gap-3 md:px-7 md:py-0 ${inShell ? 'md:sticky md:inset-x-auto md:mt-auto md:rounded-lg md:border' : ''}`
  return (
    <>
    <nav ref={bar} aria-label="Điều hướng câu hỏi" className={barCls}>
      <ol ref={list} onScroll={measure} style={mask ? { maskImage: mask, WebkitMaskImage: mask } : undefined} className="relative flex min-w-0 gap-1 overflow-x-auto [scrollbar-width:none] [&::-webkit-scrollbar]:hidden">
        {Array.from({ length: count }, (_, i) => {
          const correct = checked?.[i]
          const label = correct === true ? ', đúng' : correct === false ? ', sai' : answered[i] ? ', đã làm' : ''
          const cur = i === index
          const pending = answered[i] && correct === null // đã trả lời, chưa kiểm tra
          let color = 'border-line bg-muted text-ink-secondary'
          if (correct === true || (correct === undefined && answered[i])) color = 'border-success bg-success-bg text-success-fg'
          else if (correct === false) color = 'border-danger bg-danger-bg text-danger-fg'
          else if (cur) color = 'border-brand bg-brand-soft text-brand-strong'
          else if (answered[i]) color = 'border-ink-muted bg-[#e4dbd3] text-ink'
          if (cur) color += ' font-black ring-2 ring-brand ring-offset-1'

          return (
            <li key={i}>
              <button
                type="button"
                disabled={disabled}
                aria-label={`Câu ${i + 1}${label}`}
                aria-current={i === index ? 'step' : undefined}
                onClick={() => onGo(i)}
                className="grid size-11 shrink-0 place-items-center"
              >
                <span className={`relative grid size-9 place-items-center rounded-[10px] border text-[15px] font-extrabold ${color}`}>
                  {i + 1}
                  {pending && <span aria-hidden="true" className="absolute right-1 top-1 size-1.5 rounded-full bg-ink-secondary" />}
                </span>
              </button>
            </li>
          )
        })}
      </ol>
      <div className="flex shrink-0 justify-end gap-1.5 md:gap-2">
        {check && ready ? (
          <button type="button" disabled={disabled || check.disabled} onClick={check.onCheck} data-key-enter className={pillPrimary}>
            Kiểm tra
          </button>
        ) : last ? (
          <button type="button" disabled={disabled || submitDisabled} onClick={onSubmit} data-key-enter className={next}>
            {submitLabel}
          </button>
        ) : (
          <button type="button" disabled={disabled} onClick={() => onGo(index + 1)} data-key-enter={check ? undefined : true} className={next}>
            {check ? 'Bỏ qua' : 'Câu tiếp'}
          </button>
        )}
        {send && (
          <button type="button" disabled={disabled || !send.enabled} onClick={send.run} className={pillPrimary}>
            {send.label ?? 'Gửi chấm'}
          </button>
        )}
      </div>
    </nav>
    {/* Thanh cố định đáy trên mobile: chừa chỗ để thẻ câu cuộn hết */}
    {!embedded && inShell && <div aria-hidden="true" className="h-[calc(3.75rem+env(safe-area-inset-bottom))] shrink-0 md:hidden" />}
    </>
  )
}
