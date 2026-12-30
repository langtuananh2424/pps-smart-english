import { useQuery } from '@tanstack/react-query'
import { useEffect, useLayoutEffect, useRef, useState, type PointerEvent } from 'react'
import { createPortal } from 'react-dom'
import cam from '../../assets/cam-chao.png'
import { Modal } from '../practice/Modal'
import { pillPrimary } from '../practice/questions/ui'
import { fetchHints } from './api'
import { CAM_DOCK_ID } from './ExamHeader'
import { LAND, SMALL, useMedia } from './useMedia'

// Cam gợi ý khi Luyện tập (FR-AI-06, Figma 07-09): bong bóng gợi ý soạn sẵn theo câu đang làm; gợi ý dài mở popup; kéo thả × để thu lên đầu trang.
// Chỉ dựng ở lượt Luyện tập: lượt Mô phỏng thi không gọi và server từ chối (D-151).
// D-163: mặc định thu gọn; chỉ tự mở khi Session đổi openKey (sai đủ ngưỡng), còn lại người học bấm Cam.
interface Props { bankId: number; attemptId: number; questionId: number; hidden: boolean; notice?: string | null; openKey?: number }

// Màn ngang thấp (khớp screen `land`): bong bóng cao hơn khoảng trống phía trên Cam thì mở popup (Figma 290:1613).
const isLand = () => typeof window.matchMedia === 'function' && window.matchMedia(LAND).matches
const DRAG_MIN = 8 // dưới ngưỡng này coi là chạm, không phải kéo
const DROP_R = 56 // bán kính vùng thả ×

type Drag = { x: number; y: number; over: boolean }

export function IeltsCam({ attemptId, questionId, hidden, notice, openKey }: Props) {
  const [collapsed, setCollapsed] = useState(true)
  const [docked, setDocked] = useState(false)
  const small = useMedia(SMALL)
  const land = useMedia(LAND)
  const [popup, setPopup] = useState(false)
  const [long, setLong] = useState(false)
  const [drag, setDrag] = useState<Drag | null>(null)
  const start = useRef<{ x: number; y: number; moved: boolean } | null>(null)
  const suppressClick = useRef(false)
  const panel = useRef<HTMLElement>(null)
  const trigger = useRef<HTMLButtonElement>(null)
  const zone = useRef<HTMLDivElement>(null)
  const q = useQuery({ queryKey: ['attempt', attemptId, 'hints'], queryFn: () => fetchHints(attemptId), retry: false, staleTime: Infinity })
  useEffect(() => {
    if (openKey) { setCollapsed(false); setDocked(false) }
  }, [openKey])
  // Đo bong bóng khi mở: cao hơn khoảng trống phía trên Cam thì chuyển sang popup.
  useLayoutEffect(() => {
    if (collapsed) { setLong(false); return }
    if (long || !isLand() || !panel.current || !trigger.current) return
    if (panel.current.scrollHeight + 16 > trigger.current.getBoundingClientRect().top) setLong(true)
  }, [collapsed, long, questionId, notice, q.data])

  const hints = q.data?.find((h) => h.questionId === questionId)?.hints ?? []
  if (hidden || (hints.length === 0 && !notice)) return null
  const detail = hints.filter((h) => h.detail)

  const onDown = (e: PointerEvent<HTMLButtonElement>) => {
    start.current = { x: e.clientX, y: e.clientY, moved: false }
    e.currentTarget.setPointerCapture?.(e.pointerId)
  }
  const onMove = (e: PointerEvent<HTMLButtonElement>) => {
    const s = start.current
    if (!s) return
    const x = e.clientX - s.x, y = e.clientY - s.y
    if (!s.moved && Math.hypot(x, y) < DRAG_MIN) return
    s.moved = true
    const z = zone.current?.getBoundingClientRect()
    const over = !!z && Math.hypot(e.clientX - (z.left + z.width / 2), e.clientY - (z.top + z.height / 2)) < DROP_R
    setDrag({ x, y, over })
  }
  const onUp = () => {
    const s = start.current
    start.current = null
    if (!s?.moved) return
    suppressClick.current = true // click sinh ra sau khi thả không được bật/tắt bong bóng
    if (drag?.over) { setDocked(true); setCollapsed(true); setPopup(false) }
    setDrag(null)
  }
  const onClick = () => {
    if (suppressClick.current) { suppressClick.current = false; return }
    setCollapsed((v) => !v)
  }

  // Docked: nằm trong luồng header (trước Tạm dừng) nên không chồng gì; không thấy slot thì Cam ở lại góc dưới.
  // Điện thoại dọc: Cam thu gọn luôn đậu trên thanh đầu (D-190) để không che nút Kiểm tra.
  const slot = docked || (small && !land && collapsed) ? document.getElementById(CAM_DOCK_ID) : null
  if (slot) {
    return createPortal(
      <button type="button" aria-label={docked ? 'Đưa Cam về góc dưới' : 'Hỏi Cam'} onClick={() => { setDocked(false); setCollapsed(false) }} className="grid size-11 shrink-0 place-items-center rounded-full border border-line bg-surface p-0.5">
        <img src={cam} alt="" className="size-full object-contain" />
      </button>,
      slot,
    )
  }
  const modal = popup || (long && !collapsed)
  return (
    <aside aria-label="Cam gợi ý" className="fixed bottom-[calc(152px+env(safe-area-inset-bottom))] right-3 z-10 flex max-w-[calc(100vw-1.5rem)] flex-col items-end gap-2 md:bottom-[88px] md:right-7 land:bottom-[60px]">
      {!collapsed && !long && !drag && (
        <section ref={panel} aria-label="Gợi ý của Cam" className="w-[282px] rounded-[20px] border border-line bg-surface p-3.5 shadow-edge-card md:w-[326px] max-h-[60dvh] overflow-y-auto land:w-[260px]">
          <div className="flex items-center justify-between">
            <h2 className="text-[15px] font-extrabold text-brand-strong">Gợi ý của Cam</h2>
            <div className="flex gap-1">
              <button type="button" aria-label="Thu Cam lên đầu trang" onClick={() => { setDocked(true); setCollapsed(true) }} className="grid size-11 place-items-center rounded-[10px] bg-input text-[13px] font-extrabold text-ink">↑</button>
              <button type="button" aria-label="Thu gọn Cam" onClick={() => setCollapsed(true)} className="grid size-11 place-items-center rounded-[10px] bg-input text-[13px] font-extrabold text-ink">×</button>
            </div>
          </div>
          {notice && <p role="status" className="mb-2 text-sm font-extrabold text-danger-fg">{notice}</p>}
          <ul className="flex flex-col gap-2 text-sm font-semibold text-ink">
            {hints.map((h) => <li key={h.id}>{h.content}</li>)}
          </ul>
          {detail.length > 0 && <button type="button" onClick={() => setPopup(true)} className="mt-2 min-h-11 text-sm font-extrabold text-brand-strong">Xem chi tiết</button>}
        </section>
      )}
      <button
        ref={trigger} type="button" aria-expanded={!collapsed} aria-label="Hỏi Cam"
        onPointerDown={onDown} onPointerMove={onMove} onPointerUp={onUp} onPointerCancel={() => { start.current = null; setDrag(null) }} onClick={onClick}
        style={drag ? { transform: `translate(${drag.x}px, ${drag.y}px)` } : undefined}
        className="grid size-[60px] touch-none place-items-center rounded-full border border-line bg-surface p-0.5 land:size-11 md:size-[76px]"
      >
        <img src={cam} alt="" draggable={false} className="size-full select-none object-contain" />
      </button>
      {drag && (
        <div ref={zone} aria-hidden="true" data-over={drag.over} className="fixed bottom-6 left-1/2 grid size-14 -translate-x-1/2 place-items-center rounded-full bg-ink text-xl font-extrabold text-white data-[over=true]:scale-125">×</div>
      )}
      {modal && (
        <Modal title="Gợi ý của Cam" onClose={() => { setPopup(false); if (long) setCollapsed(true) }}>
          <div className="mt-3 flex max-h-[50dvh] flex-col gap-3 overflow-y-auto text-base font-semibold text-ink">
            {long && notice && <p role="status" className="font-extrabold text-danger-fg">{notice}</p>}
            {long ? hints.map((h) => <p key={h.id}>{h.content}{h.detail && <span className="mt-1 block">{h.detail}</span>}</p>) : detail.map((h) => <p key={h.id}>{h.detail}</p>)}
          </div>
          <button type="button" onClick={() => { setPopup(false); if (long) setCollapsed(true) }} className={`${pillPrimary} mt-5`}>{long ? 'Quay lại bài' : 'Đóng'}</button>
        </Modal>
      )}
    </aside>
  )
}
