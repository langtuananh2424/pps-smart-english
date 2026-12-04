import { useEffect, useLayoutEffect, useRef, useState } from 'react'
import type { SendAction } from './ai/answer'
import { pillNeutral, pillPrimary } from './questions/ui'

interface Props {
  count: number
  index: number
  answered: boolean[]
  checked?: (boolean | null | undefined)[] // null: chờ kiểm tra; undefined: dùng tiến độ cũ
  onGo: (i: number) => void
  onSubmit: () => void
  disabled?: boolean
  submitDisabled?: boolean // đang tải bản ghi lên: chưa cho nộp
  send?: SendAction | null // "Gửi chấm" của câu Viết/Nói chưa gửi
  check?: { onCheck: () => void; disabled: boolean } // câu tự chấm chưa khóa: nút chính là "Kiểm tra" (D-150, D-163)
  embedded?: boolean
  inShell?: boolean // false: màn nằm ngoài AppShell (kiểm tra đầu vào) giữ thanh cố định đáy
}

// Thanh dưới (D-190): ô số câu bên trái, MỘT nút chính bên phải (Kiểm tra → Câu tiếp → Nộp bài; câu Viết/Nói thì Gửi chấm kèm nút trung tính). Khi nhúng trong bài giảng thì nằm gọn trong section làm bài.
export function BottomBar({ count, index, answered, checked, onGo, onSubmit, disabled, submitDisabled, send, check, embedded, inShell = true }: Props) {
  const last = index === count - 1
  // Có nút chính khác (Kiểm tra, Gửi chấm) thì "Câu tiếp"/"Nộp bài" chuyển sang trung tính
  const next = check || send ? pillNeutral : pillPrimary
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
          let color = i === index ? 'border-brand bg-page text-brand-strong' : 'border-line bg-muted text-ink-secondary'
          if (correct === true || (correct === undefined && answered[i])) color = 'border-success bg-success-bg text-success-fg'
          else if (correct === false) color = 'border-danger bg-danger-bg text-danger-fg'
          else if (answered[i]) color = 'border-ink-muted bg-surface text-ink'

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
                <span className={`grid size-9 place-items-center rounded-[10px] border text-[15px] font-extrabold ${color}`}>
                  {i + 1}
                </span>
              </button>
            </li>
          )
        })}
      </ol>
      <div className="flex shrink-0 justify-end gap-1.5 md:gap-2">
        {check && (
          <button type="button" disabled={disabled || check.disabled} onClick={check.onCheck} className={pillPrimary}>
            Kiểm tra
          </button>
        )}
        {/* Kiểm tra khóa vì chưa trả lời: vẫn cho bỏ qua câu hoặc nộp bài (hộp xác nhận liệt kê câu trống) */}
        {check && !check.disabled ? null : last ? (
          <button type="button" disabled={disabled || submitDisabled} onClick={onSubmit} className={next}>
            Nộp bài
          </button>
        ) : (
          <button type="button" disabled={disabled} onClick={() => onGo(index + 1)} className={next}>
            Câu tiếp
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
