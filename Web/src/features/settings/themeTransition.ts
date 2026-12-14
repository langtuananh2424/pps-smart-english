import { flushSync } from 'react-dom'
import { settingsStore } from './settingsStore'

export interface RippleSource {
  clientX?: number
  clientY?: number
}

function resolveOrigin(
  mode: 'click' | 'corner' | 'random',
  src?: RippleSource,
): { x: number; y: number } {
  const w = typeof window !== 'undefined' ? window.innerWidth : 1200
  const h = typeof window !== 'undefined' ? window.innerHeight : 800

  if (mode === 'corner') return { x: Math.max(24, w - 32), y: 32 }
  if (mode === 'random') {
    return {
      x: Math.round(w * (0.15 + Math.random() * 0.7)),
      y: Math.round(h * (0.15 + Math.random() * 0.7)),
    }
  }
  if (src?.clientX != null && src?.clientY != null && (src.clientX > 0 || src.clientY > 0)) {
    return { x: src.clientX, y: src.clientY }
  }
  return { x: Math.round(w / 2), y: Math.round(h / 2) }
}

function spawnWaterRing(x: number, y: number, endRadius: number) {
  if (typeof document === 'undefined' || !document.body) return
  const ring = document.createElement('span')
  const size = Math.min(endRadius * 2, 1600)
  ring.setAttribute('aria-hidden', 'true')
  ring.style.cssText = [
    'position:fixed',
    `left:${x}px`,
    `top:${y}px`,
    `width:${size}px`,
    `height:${size}px`,
    'margin-left:' + -size / 2 + 'px',
    'margin-top:' + -size / 2 + 'px',
    'border-radius:9999px',
    'border:3px solid var(--pps-brand, #e8590c)',
    'opacity:0.45',
    'pointer-events:none',
    'z-index:99999',
    'transform:scale(0.02)',
  ].join(';')
  document.body.appendChild(ring)

  if (typeof ring.animate === 'function') {
    const anim = ring.animate(
      [
        { transform: 'scale(0.02)', opacity: 0.5 },
        { transform: 'scale(1)', opacity: 0 },
      ],
      { duration: 1000, easing: 'cubic-bezier(0.22, 1, 0.36, 1)' },
    )
    anim.onfinish = () => ring.remove()
  } else {
    setTimeout(() => ring.remove(), 1050)
  }
}

/** Chuyển bộ giao diện với hiệu ứng Ripple (View Transitions API + clip-path circle). */
export function runThemeRippleTransition(src: RippleSource | undefined, apply: () => void) {
  const { reduceMotion, transitionOrigin } = settingsStore.getSnapshot()
  const doc = typeof document !== 'undefined' ? (document as Document & {
    startViewTransition?: (cb: () => void) => { ready: Promise<void> }
  }) : null

  if (reduceMotion || transitionOrigin === 'none' || !doc?.startViewTransition) {
    apply()
    return
  }

  const { x, y } = resolveOrigin(transitionOrigin, src)
  const endRadius = Math.hypot(
    Math.max(x, window.innerWidth - x),
    Math.max(y, window.innerHeight - y),
  )

  try {
    const transition = doc.startViewTransition(() => {
      flushSync(() => {
        apply()
      })
    })

    spawnWaterRing(x, y, endRadius)

    transition.ready
      .then(() => {
        document.documentElement.animate(
          {
            clipPath: [`circle(0px at ${x}px ${y}px)`, `circle(${endRadius}px at ${x}px ${y}px)`],
          },
          {
            duration: 1000,
            easing: 'cubic-bezier(0.22, 1, 0.36, 1)',
            pseudoElement: '::view-transition-new(root)',
          },
        )
      })
      .catch(() => {
        /* View transition có thể bị hủy nếu người dùng bấm đổi liên tiếp */
      })
  } catch {
    apply()
  }
}
