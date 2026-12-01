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
  embedded?: boolean
}

// Thanh dưới (Figma): ô số câu; "Câu trước", "Câu tiếp"/"Nộp bài" và "Gửi chấm". Khi nhúng trong bài giảng thì nằm gọn trong section làm bài.
export function BottomBar({ count, index, answered, checked, onGo, onSubmit, disabled, submitDisabled, send, embedded }: Props) {
  const last = index === count - 1
  const next = send ? pillNeutral : pillPrimary // có "Gửi chấm" thì nó là nút chính
  const barCls = embedded
    ? 'mt-4 flex flex-col gap-2 rounded-md border border-line bg-surface px-4 py-2.5 md:flex-row md:items-center md:justify-between md:gap-3'
    : 'fixed inset-x-0 bottom-0 z-20 flex flex-col gap-1 border-t border-line bg-surface px-4 py-2 md:h-[72px] md:flex-row md:items-center md:justify-between md:gap-3 md:px-7 md:py-0'
  return (
    <nav aria-label="Điều hướng câu hỏi" className={barCls}>
      <ol className="flex min-w-0 gap-1 overflow-x-auto">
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
        <button type="button" disabled={disabled || index === 0} onClick={() => onGo(index - 1)} className={pillNeutral}>
          Câu trước
        </button>
        {last ? (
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
  )
}
