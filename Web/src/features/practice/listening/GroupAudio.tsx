import { useEffect, useRef, useState } from 'react'
import { ApiError } from '../../../lib/api'
import { completePlay, playGroup } from '../api'
import { formatClock } from '../useCountdown'
import { useDismiss } from '../useDismiss'
import type { BankGroup, PlaybackMode } from '../types'

interface Props {
  attemptId: number
  group: BankGroup
  mode: PlaybackMode
  defaultLimit?: number | null
  disabled?: boolean
  partNo?: number // nhãn "Part n" (IELTS, Figma 283:3438); bỏ trống thì không in
  sticky?: boolean // mobile: dính dưới PlayHeader khi cuộn
  src?: string // chỉ FREE: link có sẵn trong đề (kiểm tra đầu vào), không xin lượt nghe
}

const OUT = 'Đã hết lượt nghe'
const BLOCKED = 'Trình duyệt chặn tự phát, bấm để nghe.'
const RATES = [0.75, 1, 1.25]

// Thanh audio gọn của một nhóm (D-135). FREE: tự do phát/tua; EXAM/LOCKED: không tua, máy chủ đếm lượt.
export function GroupAudio({ attemptId, group, mode, defaultLimit, disabled, partNo, sticky, src }: Props) {
  const free = mode === 'FREE'
  const audio = useRef<HTMLAudioElement | null>(null)
  const started = useRef(false)
  const alive = useRef(true)
  const [playing, setPlaying] = useState(false)
  const [played, setPlayed] = useState(false) // đã phát ít nhất một lần
  const [ended, setEnded] = useState(false)
  const [remaining, setRemaining] = useState<number | undefined>()
  const [blocked, setBlocked] = useState(false) // trình duyệt chặn autoplay
  const [busy, setBusy] = useState(false)
  const [note, setNote] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [time, setTime] = useState(0)
  const [dur, setDur] = useState((group.audioDurationMs ?? 0) / 1000)
  const [vol, setVol] = useState(1)
  const [rate, setRateState] = useState(1) // chỉ FREE; giữ qua các lần nghe lại
  const [volOpen, setVolOpen] = useState(false)
  const volRoot = useRef<HTMLDivElement>(null)
  const volBtn = useRef<HTMLButtonElement>(null)
  useDismiss(volOpen, () => setVolOpen(false), volRoot, volBtn)

  const el = () => (audio.current ??= new Audio())
  // Gán src mới sẽ đặt lại playbackRate, nên áp lại mỗi lần phát.
  const setRate = (r: number) => { setRateState(r); el().playbackRate = r }
  const seekBy = (d: number) => { const a = el(); a.currentTime = Math.min(Math.max(a.currentTime + d, 0), dur || a.duration || 0) }

  async function onEnded() {
    setPlaying(false)
    setEnded(true)
    if (free) return // FREE không có lượt: gọi complete sẽ bị 409 play_not_started
    try {
      const s = await completePlay(attemptId, group.id)
      if (s.remaining != null) setRemaining(s.remaining)
    } catch (e) {
      fail(e)
    }
  }
  const endedRef = useRef(onEnded)
  endedRef.current = onEnded

  useEffect(() => {
    alive.current = true
    const a = el()
    const on = (n: string, f: () => void) => a.addEventListener(n, f)
    on('timeupdate', () => setTime(a.currentTime))
    on('loadedmetadata', () => Number.isFinite(a.duration) && setDur(a.duration))
    on('ended', () => void endedRef.current())
    on('pause', () => setPlaying(false))
    on('play', () => setPlaying(true))
    // Autoplay chỉ chạy một lần; Strict Mode dựng lại thì chỉ nối tiếp nếu đã có nguồn.
    if (mode === 'EXAM' && !disabled) {
      if (!started.current) void start()
      else if (a.src && a.paused && !a.ended) void a.play().catch(() => {})
    }
    return () => {
      alive.current = false
      a.pause()
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [])

  function fail(e: unknown) {
    if (e instanceof ApiError && e.code === 'play_limit_reached') {
      setRemaining(0)
      setEnded(true)
      setNote(OUT)
    } else if (e instanceof ApiError && e.status === 409) setNote('Đang phát, vui lòng đợi.')
    else setError(e instanceof ApiError ? e.message : 'Không phát được audio, thử lại.')
  }

  // Mỗi lần phát lấy url mới (presigned ngắn hạn), không giữ lại.
  async function start() {
    started.current = true
    setBusy(true)
    setError(null)
    setNote(null)
    try {
      const g = src ? { url: src, remaining: undefined } : await playGroup(attemptId, group.id)
      if (g.remaining != null) setRemaining(g.remaining)
      if (!alive.current) return
      const a = el()
      a.src = g.url
      a.playbackRate = free ? rate : 1
      setEnded(false)
      setPlayed(true)
      setTime(0)
      await a.play().catch((e) => {
        if (e?.name !== 'NotAllowedError') throw e
        setBlocked(true) // lượt đã tính, chờ người dùng bấm "Bắt đầu nghe"
      })
    } catch (e) {
      fail(e)
    } finally {
      setBusy(false)
    }
  }

  const begin = () => {
    setBlocked(false)
    void el().play()
  }
  const toggle = () => {
    const a = el()
    if (free && played && !ended) return playing ? a.pause() : void a.play()
    void start()
  }

  const exhausted = !free && ended && remaining === 0
  const label = blocked ? 'Bắt đầu nghe' : playing ? 'Tạm dừng' : ended ? 'Nghe lại' : free && played ? 'Tiếp tục' : 'Phát'
  // LOCKED/EXAM: chỉ nghe lại khi audio đã hết; đang phát thì khóa nút.
  const lock = disabled || busy || exhausted || (!free && (playing || (played && !ended)))
  const pct = dur > 0 ? Math.min(100, (time / dur) * 100) : 0
  const msg = note ?? (blocked ? BLOCKED : exhausted ? OUT : null)
  const limitText = free ? null : remaining != null ? `Còn ${remaining} lần nghe` : defaultLimit != null ? `Tổng ${defaultLimit} lần nghe` : null // luôn hiện ở mobile (D-151)
  const seekOff = disabled || !played
  const iconBtn = 'grid size-8 shrink-0 place-items-center rounded-full bg-surface text-xs font-extrabold text-ink disabled:opacity-45'

  return (
    <section aria-label="Audio" className={`flex flex-col gap-1 rounded-lg bg-subtle px-3 py-2 ${sticky ? 'sticky top-[68px] z-10 md:static' : ''}`}>
      <div className="flex flex-wrap items-center gap-x-2 gap-y-1 sm:gap-x-3">
        <button type="button" aria-label={label} disabled={lock} onClick={blocked ? begin : toggle} data-key-space={free || undefined} className="grid size-11 shrink-0 place-items-center rounded-full bg-brand text-white shadow-edge-primary transition-transform hover:scale-105 disabled:bg-muted disabled:text-ink-muted disabled:shadow-none">
          <svg width="18" height="18" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">
            {playing ? <path d="M6 4h4v16H6zM14 4h4v16h-4z" /> : <path d="M7 4.5v15a1 1 0 0 0 1.5.86l12-7.5a1 1 0 0 0 0-1.72l-12-7.5A1 1 0 0 0 7 4.5z" />}
          </svg>
        </button>
        <span className="min-w-0 truncate text-sm font-extrabold text-brand-strong">
          {partNo != null && `Part ${partNo} · `}{formatClock(Math.floor(time))} / {formatClock(Math.floor(dur))}
        </span>
        {limitText && (
          <span role="status" className={`shrink-0 rounded-full px-2.5 py-1 text-xs font-extrabold ${remaining === 0 ? 'bg-danger-bg text-danger-fg' : 'bg-surface text-brand-strong'}`}>{limitText}</span>
        )}
        {free && (
          <button type="button" aria-label="Tốc độ phát" onClick={() => setRate(RATES[(RATES.indexOf(rate) + 1) % RATES.length])} className={`${iconBtn} !w-auto px-2.5 ml-auto`}>{rate}x</button>
        )}
        <div className="flex min-w-[10rem] flex-1 items-center gap-2">
          {free ? (
            <>
              <button type="button" aria-label="Lùi 5 giây" disabled={seekOff} onClick={() => seekBy(-5)} className={`${iconBtn} !w-auto px-2`}>-5s</button>
              <input
                type="range" aria-label="Tua audio" min={0} max={dur || 0} step={0.1} value={Math.min(time, dur || 0)} disabled={seekOff}
                onChange={(e) => { el().currentTime = Number(e.target.value) }}
                style={{ '--pct': `${pct}%` } as React.CSSProperties}
                className="audio-range h-[18px] min-w-0 flex-1"
              />
              <button type="button" aria-label="Tới 5 giây" disabled={seekOff} onClick={() => seekBy(5)} className={`${iconBtn} !w-auto px-2`}>+5s</button>
            </>
          ) : (
            <div role="progressbar" aria-label="Tiến độ audio" aria-valuemin={0} aria-valuemax={100} aria-valuenow={Math.round(pct)} className="h-2.5 min-w-0 flex-1 overflow-hidden rounded-full bg-muted">
              <div className="h-full bg-[#f76707]" style={{ width: `${pct}%` }} />
            </div>
          )}
        </div>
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
                onChange={(e) => { const v = Number(e.target.value); setVol(v); el().volume = v }}
                className="w-32 accent-[#f76707]"
              />
            </div>
          )}
        </div>
      </div>
      {msg && <p role="status" className="text-sm font-bold text-ink-secondary">{msg}</p>}
      {error && <p role="alert" className="rounded-md bg-danger-bg px-3 py-2 text-sm font-bold text-danger">{error}</p>}
    </section>
  )
}
