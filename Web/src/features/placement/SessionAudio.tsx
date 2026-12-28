import { useEffect, useRef, useState } from 'react'
import { ApiError } from '../../lib/api'
import { VolumeButton } from '../practice/listening/VolumeButton'
import type { BankGroup } from '../practice/types'
import { formatClock } from '../practice/useCountdown'
import { fetchListen, playListen, reportListen, reportListenOnExit } from './api'
import { sessionPlayer } from './sessionPlayer'
import type { AttemptRef, ListenState } from './types'

const REPORT_MS = 10_000
const BLOCKED = 'Trình duyệt chặn tự phát, bấm để nghe.'
const JUMP_SEC = 1 // lệch quá mức này là tua (phím media, màn khóa điện thoại)

interface Props {
  attempt: AttemptRef
  group: BankGroup
  disabled?: boolean
  onFinished?: () => void // audio vừa phát hết
}

// Audio trong ca thi (D-265): tự phát khi mới vào Part, nghe theo số lần của ca, được tạm dừng, không tua. Máy chủ giữ vị trí để nghe tiếp sau khi tải lại trang.
export function SessionAudio({ attempt, group, disabled, onFinished }: Props) {
  const at = useRef(0) // giây đã nghe tới
  const live = useRef(false) // có lần nghe đang dở mà máy này giữ link
  const sending = useRef<Promise<unknown>>(Promise.resolve()) // báo cáo lần lượt: tin cũ không đè lần nghe sau
  const [state, setState] = useState<ListenState | null>(null)
  const [playing, setPlaying] = useState(false)
  const [busy, setBusy] = useState(false)
  const [time, setTime] = useState(0)
  const [dur, setDur] = useState((group.audioDurationMs ?? 0) / 1000)
  const [error, setError] = useState<string | null>(null)
  const [blocked, setBlocked] = useState(false)
  const alive = useRef(false)
  const finished = useRef(onFinished)
  finished.current = onFinished
  const el = sessionPlayer
  const move = (sec: number) => { at.current = sec; setTime(sec) }
  const position = () => Math.round(at.current * 1000)

  const report = (ended = false) => {
    const positionMs = position()
    const sent = sending.current.then(() => reportListen(attempt, group.id, positionMs, ended))
    sending.current = sent.catch(() => {})
    return sent
  }

  async function onEnded() {
    live.current = false
    setPlaying(false)
    setBusy(true)
    // Mất mạng lúc báo hết: vẫn cho bấm nghe lại, máy chủ quyết định còn lượt hay không.
    setState((s) => s && { ...s, active: false, positionMs: 0 })
    try {
      setState(await report(true))
    } catch { /* lần bấm sau sẽ báo lỗi nếu còn mất mạng */ } finally {
      setBusy(false)
      if (alive.current) finished.current?.()
    }
  }

  useEffect(() => {
    alive.current = true
    const a = el()
    const ctl = new AbortController()
    const on = (name: string, run: () => void) => a.addEventListener(name, () => { if (live.current) run() }, { signal: ctl.signal }) // bỏ qua tiếng mở khóa và Part trước
    on('timeupdate', () => { if (!a.seeking) move(a.currentTime) })
    on('loadedmetadata', () => { if (Number.isFinite(a.duration)) setDur(a.duration) })
    on('seeking', () => { if (Math.abs(a.currentTime - at.current) > JUMP_SEC) a.currentTime = at.current })
    on('ratechange', () => { if (a.playbackRate !== 1) a.playbackRate = 1 })
    on('play', () => setPlaying(true))
    on('pause', () => {
      setPlaying(false)
      if (!a.ended) void report().catch(() => {})
    })
    on('ended', () => void onEnded())
    const timer = window.setInterval(() => { if (live.current && !a.paused) void report().catch(() => {}) }, REPORT_MS)
    const exit = () => { if (live.current) reportListenOnExit(attempt, group.id, position()) }
    window.addEventListener('pagehide', exit, { signal: ctl.signal })
    fetchListen(attempt, group.id).then(
      (s) => {
        if (ctl.signal.aborted) return
        setState(s)
        move(s.positionMs / 1000)
        if (s.used === 0 && !disabled) void start()
      },
      () => {}, // bấm phát sẽ báo lỗi thật
    )
    return () => {
      alive.current = false
      ctl.abort()
      window.clearInterval(timer)
      exit()
      live.current = false
      a.pause()
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps -- mỗi đoạn audio dựng một lần (key theo nhóm)
  }, [])

  useEffect(() => { if (disabled) el().pause() }, [disabled])

  const resume = () => el().play().catch((e) => {
    if (e?.name === 'NotAllowedError') setBlocked(true) // lượt đã mở, bấm là nghe từ đầu
    else if (e?.name !== 'AbortError') throw e
  })

  const toggle = () => (playing ? el().pause() : void start())

  async function start() {
    const a = el()
    setBusy(true)
    setError(null)
    setBlocked(false)
    try {
      if (live.current && !a.error) return await resume()
      await sending.current
      const g = await playListen(attempt, group.id)
      if (!alive.current) return
      setState({ limit: g.limit, remaining: g.remaining, used: 1, positionMs: g.positionMs, active: true })
      move(g.positionMs / 1000)
      a.src = g.url
      a.currentTime = at.current // chưa tải xong thì trình duyệt nhớ làm vị trí bắt đầu
      live.current = true
      await resume()
    } catch (e) {
      if (e instanceof ApiError && e.code === 'play_limit_reached') setState((s) => s && { ...s, remaining: 0, active: false })
      else setError(e instanceof ApiError ? e.message : 'Không phát được audio, thử lại.')
    } finally {
      setBusy(false)
    }
  }

  const out = !!state && !state.active && state.remaining === 0
  const label = playing ? 'Tạm dừng' : state?.active ? 'Tiếp tục' : state?.used ? 'Nghe lại' : 'Phát'
  const left = !state || state.remaining == null ? null : out ? 'Hết lượt nghe' : state.active && state.remaining === 0 ? 'Lần nghe cuối' : `Còn ${state.remaining} lần nghe`
  const pct = dur > 0 ? Math.min(100, (time / dur) * 100) : 0

  return (
    <section aria-label="Audio" className="flex flex-col gap-1 rounded-lg bg-subtle px-3 py-2">
      <div className="flex flex-wrap items-center gap-x-2 gap-y-1 sm:gap-x-3">
        <button type="button" aria-label={label} disabled={disabled || busy || out} onClick={toggle} data-key-space className="grid size-11 shrink-0 place-items-center rounded-full bg-brand text-white shadow-edge-primary transition-transform hover:scale-105 disabled:bg-muted disabled:text-ink-muted disabled:shadow-none">
          <svg width="18" height="18" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">
            {playing ? <path d="M6 4h4v16H6zM14 4h4v16h-4z" /> : <path d="M7 4.5v15a1 1 0 0 0 1.5.86l12-7.5a1 1 0 0 0 0-1.72l-12-7.5A1 1 0 0 0 7 4.5z" />}
          </svg>
        </button>
        <span className="text-sm font-extrabold text-brand-strong">{formatClock(Math.floor(time))} / {formatClock(Math.floor(dur))}</span>
        {left && <span role="status" className={`shrink-0 rounded-full px-2.5 py-1 text-xs font-extrabold ${out ? 'bg-danger-bg text-danger-fg' : 'bg-surface text-brand-strong'}`}>{left}</span>}
        <div role="progressbar" aria-label="Tiến độ audio" aria-valuemin={0} aria-valuemax={100} aria-valuenow={Math.round(pct)} className="h-2.5 min-w-[8rem] flex-1 overflow-hidden rounded-full bg-muted">
          <div className="h-full bg-[#f76707]" style={{ width: `${pct}%` }} />
        </div>
        <VolumeButton initial={el().volume} onVolume={(v) => { el().volume = v }} />
      </div>
      {blocked && !playing && <p role="status" className="text-sm font-bold text-ink-secondary">{BLOCKED}</p>}
      {error && <p role="alert" className="rounded-md bg-danger-bg px-3 py-2 text-sm font-bold text-danger">{error}</p>}
    </section>
  )
}
