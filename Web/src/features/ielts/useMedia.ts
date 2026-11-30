import { useEffect, useState } from 'react'

export const LAND = '(orientation: landscape) and (max-height: 500px)' // trùng breakpoint land của Tailwind
export const SMALL = '(max-width: 767px)'

const has = () => typeof window !== 'undefined' && typeof window.matchMedia === 'function'

// Môi trường không có matchMedia (jsdom) coi như desktop.
export function useMedia(query: string) {
  const [on, setOn] = useState(() => has() && window.matchMedia(query).matches)
  useEffect(() => {
    if (!has()) return
    const mq = window.matchMedia(query)
    const sync = () => setOn(mq.matches)
    sync()
    mq.addEventListener?.('change', sync)
    return () => mq.removeEventListener?.('change', sync)
  }, [query])
  return on
}
