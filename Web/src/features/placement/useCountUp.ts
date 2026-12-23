import { useEffect, useState } from 'react'

// Số chạy từ 0 tới đích; không cho chuyển động thì hiện ngay đích.
export function useCountUp(target: number, run: boolean, durationMs = 900): number {
  const [value, setValue] = useState(run ? 0 : target)
  useEffect(() => {
    if (!run) return setValue(target)
    const start = performance.now()
    let raf = requestAnimationFrame(function tick(now) {
      const t = Math.min(1, Math.max(0, (now - start) / durationMs))
      setValue(t === 1 ? target : target * (1 - (1 - t) ** 3))
      if (t < 1) raf = requestAnimationFrame(tick)
    })
    return () => cancelAnimationFrame(raf)
  }, [target, run, durationMs])
  return value
}
