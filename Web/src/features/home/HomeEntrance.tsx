import { useAnimate } from 'motion/react-mini'
import { useLayoutEffect, type RefObject } from 'react'

const ENTRANCE_WINDOW_MS = 200
const READY_CARD_WINDOW_MS = 120

export function HomeEntrance({ cards, startedAt }: {
  cards: RefObject<HTMLDivElement | null>
  startedAt: number
}) {
  const [, animate] = useAnimate()

  useLayoutEffect(() => {
    const root = cards.current
    const remaining = startedAt + ENTRANCE_WINDOW_MS - performance.now()
    const reducedMotion = window.matchMedia('(prefers-reduced-motion: reduce)')
    if (!root || remaining <= 0 || reducedMotion.matches || document.hidden) return

    const seen = new WeakSet<HTMLElement>()
    function reveal(allowAnimation: boolean) {
      if (!root) return
      for (const group of root.querySelectorAll<HTMLElement>('[data-home-entrance]')) {
        if (seen.has(group)) continue
        seen.add(group)
        if (!allowAnimation || reducedMotion.matches || document.hidden || group.matches(':focus-within')) continue

        const { bottom, top } = group.getBoundingClientRect()
        if (bottom <= 0 || top >= window.innerHeight) continue
        animate(group, { opacity: [0.94, 1], transform: ['translateY(3px)', 'none'] }, {
          duration: 0.22,
          delay: Number(group.dataset.homeEntrance) * 0.06,
          ease: 'easeOut',
        })
      }
    }

    // Skip already visible groups if the optional chunk misses the entrance.
    reveal(performance.now() - startedAt < READY_CARD_WINDOW_MS)
    const observer = new MutationObserver(() => reveal(performance.now() - startedAt < ENTRANCE_WINDOW_MS))
    observer.observe(root, { subtree: true, childList: true, attributeFilter: ['data-home-entrance'] })
    const timeout = window.setTimeout(() => observer.disconnect(), remaining)
    return () => {
      window.clearTimeout(timeout)
      observer.disconnect()
    }
  }, [animate, cards, startedAt])

  return null
}
