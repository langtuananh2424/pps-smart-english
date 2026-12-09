import { useEffect, useRef, useState, type KeyboardEvent, type PointerEvent } from 'react'
import { smBtn } from '../fields'
import { trapTab } from '../focusTrap'

interface Rect {
  x: number
  y: number
  w: number
  h: number
}
const MIN = 16
const STEP = 8

interface Props {
  src: string
  onCancel: () => void
  onDone: (file: File) => Promise<void>
}

// Hộp thoại cắt ảnh tối giản: kéo chuột chọn vùng (hoặc phím mũi tên, Shift để đổi cỡ), "Cắt" vẽ vùng ra canvas.
export function CropDialog({ src, onCancel, onDone }: Props) {
  const img = useRef<HTMLImageElement>(null)
  const start = useRef<{ x: number; y: number } | null>(null)
  const [rect, setRect] = useState<Rect | null>(null)
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  const dialog = useRef<HTMLDivElement>(null)

  // Vào hộp thoại khi mở, trả tiêu điểm về nút đã mở khi đóng.
  useEffect(() => {
    const opener = document.activeElement as HTMLElement | null
    dialog.current?.focus()
    return () => {
      if (opener?.isConnected) opener.focus()
    }
  }, [])

  // Capture trên window + stopPropagation: Esc/Tab chỉ thuộc hộp thoại này, không lọt xuống popup bên dưới.
  useEffect(() => {
    const onKey = (e: globalThis.KeyboardEvent) => {
      if (e.key === 'Tab') return trapTab(e, dialog.current)
      if (e.key !== 'Escape') return
      e.stopPropagation()
      onCancel()
    }
    window.addEventListener('keydown', onKey, true)
    return () => window.removeEventListener('keydown', onKey, true)
  }, [onCancel])

  const bounds = () => ({ w: img.current?.clientWidth ?? 0, h: img.current?.clientHeight ?? 0 })
  const at = (e: PointerEvent) => {
    const b = img.current!.getBoundingClientRect()
    const { w, h } = bounds()
    return { x: Math.min(Math.max(e.clientX - b.left, 0), w), y: Math.min(Math.max(e.clientY - b.top, 0), h) }
  }
  const drag = (e: PointerEvent) => {
    if (!start.current) return
    const p = at(e)
    const s = start.current
    setRect({ x: Math.min(s.x, p.x), y: Math.min(s.y, p.y), w: Math.abs(p.x - s.x), h: Math.abs(p.y - s.y) })
  }
  const key = (e: KeyboardEvent) => {
    const d = ({ ArrowLeft: [-1, 0], ArrowRight: [1, 0], ArrowUp: [0, -1], ArrowDown: [0, 1] } as Record<string, number[]>)[e.key]
    if (!d || !rect) return
    e.preventDefault()
    const { w, h } = bounds()
    setRect(
      e.shiftKey
        ? { ...rect, w: Math.min(Math.max(rect.w + d[0] * STEP, MIN), w - rect.x), h: Math.min(Math.max(rect.h + d[1] * STEP, MIN), h - rect.y) }
        : { ...rect, x: Math.min(Math.max(rect.x + d[0] * STEP, 0), w - rect.w), y: Math.min(Math.max(rect.y + d[1] * STEP, 0), h - rect.h) },
    )
  }

  const crop = async () => {
    const el = img.current
    if (!el || !rect || rect.w < MIN || rect.h < MIN) return setError('Kéo trên ảnh để chọn vùng cần giữ.')
    setBusy(true)
    setError('')
    try {
      const k = el.naturalWidth / el.clientWidth
      const canvas = document.createElement('canvas')
      canvas.width = Math.round(rect.w * k)
      canvas.height = Math.round(rect.h * k)
      canvas.getContext('2d')!.drawImage(el, rect.x * k, rect.y * k, rect.w * k, rect.h * k, 0, 0, canvas.width, canvas.height)
      const blob = await new Promise<Blob | null>((ok) => canvas.toBlob(ok, 'image/webp', 0.92))
      if (!blob) throw new Error('empty')
      await onDone(new File([blob], 'crop', { type: blob.type }))
    } catch (e) {
      // toBlob ném SecurityError khi kho ảnh không trả CORS (canvas bị "tainted")
      setError(e instanceof DOMException && e.name === 'SecurityError' ? 'Kho ảnh chưa cho phép cắt ảnh. Hãy báo quản trị hệ thống.' : e instanceof Error && e.message !== 'empty' ? e.message : 'Không cắt được ảnh, vui lòng thử lại.')
      setBusy(false)
    }
  }

  return (
    <div ref={dialog} tabIndex={-1} role="dialog" aria-modal="true" aria-labelledby="crop-title" className="outline-none fixed inset-0 z-50 grid place-items-center bg-black/50 p-4">
      <div className="flex max-h-full w-full max-w-2xl flex-col gap-3 overflow-auto rounded-md bg-surface p-4">
        <h2 id="crop-title" className="text-lg font-extrabold text-ink">
          Cắt ảnh
        </h2>
        <div
          className="relative mx-auto w-fit max-w-full touch-none select-none"
          onPointerDown={(e) => {
            start.current = at(e)
            setRect(null)
            e.currentTarget.setPointerCapture?.(e.pointerId)
          }}
          onPointerMove={drag}
          onPointerUp={() => (start.current = null)}
        >
          <img
            ref={img}
            src={src}
            crossOrigin="anonymous"
            alt="Ảnh cần cắt"
            draggable={false}
            className="block max-h-[60vh] max-w-full"
            onLoad={(e) => setRect({ x: 0, y: 0, w: e.currentTarget.clientWidth, h: e.currentTarget.clientHeight })}
            onError={() => setError('Không tải được ảnh để cắt. Hãy thử tải ảnh lên lại.')}
          />
          {rect && (
            <div
              tabIndex={0}
              role="group"
              aria-label="Vùng giữ lại. Mũi tên để dời, Shift cùng mũi tên để đổi cỡ."
              onKeyDown={key}
              style={{ left: rect.x, top: rect.y, width: rect.w, height: rect.h }}
              className="absolute border-2 border-brand shadow-[0_0_0_9999px_rgba(0,0,0,0.5)] outline-none focus-visible:ring-2 focus-visible:ring-brand"
            />
          )}
        </div>
        {error && (
          <p role="alert" className="text-sm font-bold text-danger-fg">
            {error}
          </p>
        )}
        <div className="flex justify-end gap-2">
          <button type="button" className={smBtn} onClick={onCancel}>
            Hủy
          </button>
          <button type="button" className={smBtn} disabled={busy} onClick={() => void crop()}>
            {busy ? 'Đang cắt...' : 'Cắt'}
          </button>
        </div>
      </div>
    </div>
  )
}
