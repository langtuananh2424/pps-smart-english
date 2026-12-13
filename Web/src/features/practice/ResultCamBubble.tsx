import { useState } from 'react'
import { CamMascot, type CamMood } from '../gamification/cam/CamMascot'

// Bong bóng Cam nổi ở màn kết quả / chờ chấm (Figma 331-7661): chỉ có lời nhắn soạn sẵn, đóng được.
export function ResultCamBubble({ message, mood = 'idle' }: { message: string; mood?: CamMood }) {
  const [open, setOpen] = useState(true)
  return (
    <aside aria-label="Cam" className="fixed bottom-[148px] right-4 z-10 flex max-w-[calc(100vw-2rem)] flex-col items-end gap-2 md:bottom-[96px] md:right-7">
      {open && (
        <div className="flex w-[282px] flex-col gap-1 rounded-[20px] border border-line bg-surface p-3.5 shadow-edge-card">
          <div className="flex items-center justify-between">
            <h2 className="text-[15px] font-extrabold text-brand-strong">Cam</h2>
            <button type="button" aria-label="Đóng" onClick={() => setOpen(false)} className="grid size-9 place-items-center rounded-[10px] bg-input text-[13px] font-extrabold text-ink focus-visible:outline-2 focus-visible:outline-brand">×</button>
          </div>
          <p className="text-sm font-semibold text-ink">{message}</p>
        </div>
      )}
      <div className="size-[60px] rounded-full border border-line bg-surface p-0.5 md:size-[76px]"><CamMascot mood={mood} /></div>
    </aside>
  )
}
