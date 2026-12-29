import { useRef, useState } from 'react'
import { useDismiss } from '../useDismiss'

export const iconBtn = 'grid size-12 min-w-12 shrink-0 md:size-8 md:min-w-8 place-items-center rounded-full bg-surface text-xs font-extrabold text-ink disabled:opacity-45'

// Âm lượng của thanh audio; điện thoại dùng phím cứng nên ẩn.
export function VolumeButton({ onVolume, initial = 1 }: { onVolume: (v: number) => void; initial?: number }) {
  const [vol, setVol] = useState(initial)
  const [volOpen, setVolOpen] = useState(false)
  const volRoot = useRef<HTMLDivElement>(null)
  const volBtn = useRef<HTMLButtonElement>(null)
  useDismiss(volOpen, () => setVolOpen(false), volRoot, volBtn)
  return (
    <div ref={volRoot} className="relative hidden shrink-0 sm:block">
      <button ref={volBtn} type="button" aria-label="Âm lượng" aria-expanded={volOpen} onClick={() => setVolOpen((o) => !o)} className={iconBtn}>
        <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
          <path d="M11 5 6 9H2v6h4l5 4V5z" />
          {vol > 0 && <path d="M15.5 8.5a5 5 0 0 1 0 7" />}
          {vol > 0.5 && <path d="M19 5a10 10 0 0 1 0 14" />}
          {vol === 0 && <path d="m22 9-6 6M16 9l6 6" />}
        </svg>
      </button>
      {volOpen && (
        <div className="absolute right-0 top-full z-10 mt-2 rounded-md border border-line bg-surface p-3 shadow-lg">
          <input
            type="range" aria-label="Mức âm lượng" min={0} max={1} step={0.05} value={vol} autoFocus
            onChange={(e) => { const v = Number(e.target.value); setVol(v); onVolume(v) }}
            className="w-32 accent-[#f76707]"
          />
        </div>
      )}
    </div>
  )
}
