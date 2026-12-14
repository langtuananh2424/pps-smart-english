import { createContext, useContext, useSyncExternalStore } from 'react'

export type SfxKind = 'pop' | 'correct' | 'wrong' | 'complete'

const MUTE_KEY = 'pps.sfx.muted'

export const SfxContext = createContext(false)

export function isSfxMuted(): boolean {
  try {
    return typeof localStorage !== 'undefined' && localStorage.getItem(MUTE_KEY) === '1'
  } catch {
    return false
  }
}

export function setSfxMuted(muted: boolean): void {
  try {
    if (typeof localStorage === 'undefined') return
    if (muted) localStorage.setItem(MUTE_KEY, '1')
    else localStorage.removeItem(MUTE_KEY)
  } catch {
    // Bỏ qua khi trình duyệt chặn storage (private mode / sandbox).
  }
}

// Bài đang làm báo "có SFX" để công tắc ở Cài đặt nhanh (AppShell) biết có nên hiện.
let available = false
const listeners = new Set<() => void>()
export function setSfxAvailable(v: boolean): void {
  if (available === v) return
  available = v
  listeners.forEach((l) => l())
}
export function useSfxAvailable(): boolean {
  return useSyncExternalStore((cb) => (listeners.add(cb), () => void listeners.delete(cb)), () => available)
}

let sharedCtx: AudioContext | null = null

function audioContext(): AudioContext | null {
  if (typeof window === 'undefined') return null
  const Ctor = window.AudioContext ?? (window as Window & { webkitAudioContext?: typeof AudioContext }).webkitAudioContext
  if (!Ctor) return null
  try {
    sharedCtx ??= new Ctor()
    if (sharedCtx.state === 'suspended') void sharedCtx.resume().catch(() => {})
    return sharedCtx
  } catch {
    return null
  }
}

function soundVolumeFactor(): number {
  try {
    const raw = typeof localStorage !== 'undefined' ? localStorage.getItem('pps-ui-settings-v1') : null
    if (!raw) return 0.8
    const parsed = JSON.parse(raw) as { soundEnabled?: boolean; soundVolume?: number }
    if (parsed.soundEnabled === false) return 0
    return Math.min(1, Math.max(0, (parsed.soundVolume ?? 80) / 100))
  } catch {
    return 0.8
  }
}

function tone(ctx: AudioContext, freq: number, delay: number, duration: number, gainPeak: number, type: OscillatorType = 'sine', endFreq?: number) {
  const vol = soundVolumeFactor()
  if (vol <= 0) return
  const start = ctx.currentTime + delay
  const osc = ctx.createOscillator()
  const gain = ctx.createGain()
  osc.type = type
  osc.frequency.setValueAtTime(freq, start)
  if (endFreq != null) osc.frequency.exponentialRampToValueAtTime(endFreq, start + duration)

  gain.gain.setValueAtTime(0.0001, start)
  gain.gain.linearRampToValueAtTime(Math.max(0.0002, gainPeak * vol), start + 0.012)
  gain.gain.exponentialRampToValueAtTime(0.0001, start + duration)

  osc.connect(gain)
  gain.connect(ctx.destination)
  osc.start(start)
  osc.stop(start + duration + 0.02)
}

export function playSfx(kind: SfxKind): void {
  // Tab đang ẩn thì không phát: tiếng "ting" bất chợt khi người học ở tab khác gây khó chịu (HV-GAME-12).
  if (isSfxMuted() || (typeof document !== 'undefined' && document.hidden)) return
  const ctx = audioContext()
  if (!ctx) return
  try {
    if (kind === 'pop') {
      tone(ctx, 520, 0, 0.055, 0.055, 'sine', 680)
    } else if (kind === 'correct') {
      tone(ctx, 523.25, 0, 0.11, 0.08, 'triangle')
      tone(ctx, 659.25, 0.07, 0.14, 0.085, 'triangle')
      tone(ctx, 783.99, 0.14, 0.18, 0.09, 'sine')
    } else if (kind === 'wrong') {
      tone(ctx, 250, 0, 0.12, 0.065, 'triangle', 210)
      tone(ctx, 195, 0.09, 0.15, 0.06, 'sine', 165)
    } else if (kind === 'complete') {
      tone(ctx, 523.25, 0, 0.12, 0.08, 'triangle')
      tone(ctx, 659.25, 0.08, 0.12, 0.08, 'triangle')
      tone(ctx, 783.99, 0.16, 0.14, 0.085, 'triangle')
      tone(ctx, 1046.5, 0.24, 0.26, 0.095, 'sine')
    }
  } catch {
    // Không để lỗi âm thanh làm gián đoạn luồng làm bài.
  }
}

export function useSfx(): (kind: SfxKind) => void {
  const allowed = useContext(SfxContext)
  return (kind) => {
    if (allowed) playSfx(kind)
  }
}
