import { useRef, useState } from 'react'
import { Button, Field, Label, staffIcon } from '../../../components/staff'

function useCopy(text: string, onFail?: () => void) {
  const [state, setState] = useState<'' | 'done' | 'failed'>('')
  const copy = () =>
    Promise.resolve()
      .then(() => navigator.clipboard.writeText(text))
      .then(
        () => setState('done'),
        () => {
          onFail?.()
          setState('failed')
        },
      )
  return { state, copy }
}

// Nút chép trong bảng; relative z-10 để không bị liên kết phủ cả dòng nuốt mất.
export function CopyButton({ url, name }: { url: string; name: string }) {
  const { state, copy } = useCopy(url)
  return (
    <span className="relative z-10 inline-flex items-center gap-2">
      <Button icon={staffIcon.copy} aria-label={`Chép link ${name}`} onClick={copy}>
        Chép link
      </Button>
      <span role="status" className={`text-xs font-bold ${state === 'failed' ? 'text-danger-fg' : 'text-success-fg'}`}>
        {state === 'done' ? 'Đã chép.' : state === 'failed' ? 'Không chép được.' : ''}
      </span>
    </span>
  )
}

export function CopyLink({ url }: { url: string }) {
  const input = useRef<HTMLDivElement>(null)
  // Trình duyệt chặn clipboard thì bôi đen sẵn để chép tay.
  const { state, copy } = useCopy(url, () => input.current?.querySelector('input')?.select())
  return (
    <div className="flex flex-col gap-1.5">
      <Label htmlFor="pl-url">Link làm bài</Label>
      <div ref={input} className="flex flex-col gap-2 sm:flex-row">
        <Field id="pl-url" readOnly value={url} onFocus={(e) => e.currentTarget.select()} className="min-w-0 flex-1" />
        <Button variant="primary" onClick={copy}>
          Chép link
        </Button>
      </div>
      <p role="status" className={`text-xs font-bold ${state === 'failed' ? 'text-danger-fg' : 'text-success-fg'}`}>
        {state === 'done' ? 'Đã chép.' : state === 'failed' ? 'Không chép được. Nhấn Ctrl+C.' : ''}
      </p>
    </div>
  )
}
