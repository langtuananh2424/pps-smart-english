import { useEffect, useRef, type RefObject } from 'react'
import { prefersReducedMotion } from '../../lib/motion'
import { useSfx } from './sfx'

export interface QuestionFeedbackEvent {
  id: number
  correct: boolean
}

const playedEvents = new WeakSet<QuestionFeedbackEvent>()
type PracticeAnimate = typeof import('motion/mini')['animate']
let loadedAnimate: PracticeAnimate | undefined
let motionRequest: Promise<PracticeAnimate | undefined> | undefined

const confetti = [
  [-76, -34, 'bg-brand'],
  [-53, -63, 'bg-success'],
  [-25, -79, 'bg-ai'],
  [4, -58, 'bg-brand'],
  [28, -72, 'bg-reward-star'],
  [49, -51, 'bg-success'],
  [73, -31, 'bg-ai'],
  [-43, -24, 'bg-reward-star'],
] as const

export function allowsMotion() {
  const connection = (navigator as Navigator & {
    connection?: { saveData?: boolean; effectiveType?: string }
  }).connection
  return !!Element.prototype.animate && !document.hidden
    && !prefersReducedMotion()
    && !connection?.saveData && (!connection?.effectiveType || connection.effectiveType === '4g')
}

function loadPracticeMotion() {
  motionRequest ??= import('motion/mini').then(
    ({ animate }) => {
      loadedAnimate = animate
      return animate
    },
    () => {
      motionRequest = undefined
      return undefined
    },
  )
  return motionRequest
}

export function preloadPracticeMotion() {
  if (allowsMotion()) void loadPracticeMotion()
}

export function readyPracticeMotion() {
  return loadedAnimate && allowsMotion() ? loadedAnimate : undefined
}

export function QuestionFeedbackMotion({ event, celebrate, answerRef }: {
  event?: QuestionFeedbackEvent
  celebrate: boolean
  answerRef?: RefObject<HTMLElement | null>
}) {
  const overlay = useRef<HTMLSpanElement>(null)
  const sfx = useSfx()

  useEffect(() => {
    const layer = overlay.current
    if (!event || !layer) return

    let active = true
    let shake: Animation | undefined
    const animations: { cancel: () => void }[] = []
    // A new response can survive an answer view remount, but its effect should not replay.
    queueMicrotask(() => {
      if (!active || playedEvents.has(event)) return
      playedEvents.add(event)
      sfx(event.correct ? 'correct' : 'wrong')
      if (!allowsMotion()) return

      if (!event.correct) {
        const answer = answerRef?.current ?? layer.parentElement
        shake = answer?.animate(
          { translate: ['0px', '-4px', '4px', '-2px', '2px', '0px'] },
          { duration: 220, easing: 'ease-out' },
        )
        return
      }
      if (!celebrate) return

      const started = performance.now()
      void loadPracticeMotion().then((animate) => {
        if (!animate || !active || performance.now() - started > 180 || !allowsMotion()) return

        for (const [x, y, color] of confetti) {
          const piece = document.createElement('span')
          piece.className = `absolute left-1/2 top-1/2 size-1.5 rounded-sm ${color}`
          layer.append(piece)
          animations.push(animate(piece, {
            opacity: [0, 1, 1, 0],
            transform: ['translate(0, 0) rotate(0deg)', `translate(${x}px, ${y}px) rotate(${x * 2}deg)`],
          }, { duration: 0.42, ease: 'easeOut', onComplete: () => piece.remove() }))
        }
      })
    })
    return () => {
      active = false
      shake?.cancel()
      for (const animation of animations) animation.cancel()
      layer.replaceChildren()
    }
  }, [answerRef, celebrate, event])

  return <span ref={overlay} aria-hidden="true" className="pointer-events-none absolute -inset-y-20 inset-x-0 z-10 overflow-hidden" />
}
