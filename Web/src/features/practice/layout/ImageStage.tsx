import { useState } from 'react'
import type { LayoutImage } from '../types'

export interface Marker { key: string; label: string; x: number; y: number }
const pct = (n: number) => Math.min(100, Math.max(0, n))

// Ảnh co giãn theo khung; điểm đặt theo % của ảnh nên đúng vị trí ở mọi cỡ màn hình.
export function ImageStage({ image, alt, markers }: { image?: LayoutImage; alt: string; markers: Marker[] }) {
  const [zoom, setZoom] = useState(false)
  if (!image) return <p className="rounded-md bg-muted p-3 text-sm font-semibold text-ink-secondary">Chưa có hình cho phần này.</p>
  return (
    <div className="flex flex-col items-start gap-2">
      <button type="button" aria-pressed={zoom} onClick={() => setZoom((z) => !z)} className="min-h-12 rounded-full border border-line bg-surface px-4 text-sm font-extrabold text-brand-strong md:hidden">
        {zoom ? 'Thu nhỏ hình' : 'Phóng to hình'}
      </button>
      <div className="w-full overflow-x-auto">
        <div className={`relative mx-auto ${zoom ? 'w-[200%] md:w-fit md:max-w-full' : 'w-fit max-w-full'}`}>
          <img src={image.url} alt={alt} width={image.width} height={image.height} className={`block h-auto max-w-full rounded-md ${zoom ? 'w-full md:max-h-[70dvh] md:w-auto' : 'max-h-[70dvh] w-auto'}`} />
          {markers.map((m) => (
            <span key={m.key} aria-hidden style={{ left: `${pct(m.x)}%`, top: `${pct(m.y)}%` }} className="absolute grid size-7 -translate-x-1/2 -translate-y-1/2 place-items-center rounded-full bg-brand text-xs font-extrabold text-white ring-2 ring-white">
              {m.label}
            </span>
          ))}
        </div>
      </div>
    </div>
  )
}
