import { useEffect, useRef } from 'react'

export const ONSET_LEVEL = 0.2 // mức âm (0..1 của useRecorder) coi là đã bắt đầu nói
const ONSET_SAMPLES = 2 // cần liên tiếp ~300 ms (useRecorder lấy mẫu mỗi 150 ms) để tránh tiếng ồn thoáng qua

// D-183: đo thời gian từ lúc phát xong câu hỏi (origin = performance.now() lúc đó) đến lúc phát hiện tiếng nói đầu tiên (reflexMs);
// recorder bật trễ vẫn tính từ origin. Không có origin thì tính từ lúc bắt đầu ghi. Ghi lại thì đo lại từ đầu.
// shortcut: mẫu trùng giá trị liên tiếp không kích hoạt lại effect nên có thể trễ một mẫu, chấp nhận vì sai số ~150 ms.
export function useSpeechOnset(recording: boolean, level: number, origin?: { current: number | null }) {
  const t0 = useRef(0)
  const first = useRef<number | null>(null)
  const run = useRef({ since: 0, n: 0 })
  useEffect(() => {
    if (!recording) return
    t0.current = origin?.current ?? performance.now()
    first.current = null
    run.current = { since: 0, n: 0 }
  }, [recording])
  useEffect(() => {
    if (!recording || first.current != null) return
    const r = run.current
    if (level < ONSET_LEVEL) { r.n = 0; return }
    if (r.n === 0) r.since = performance.now() - t0.current
    if (++r.n >= ONSET_SAMPLES) first.current = Math.round(r.since)
  }, [level, recording])
  return () => first.current
}
