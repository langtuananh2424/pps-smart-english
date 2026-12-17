import { useState } from 'react'
import { ApiError } from '../../../lib/api'
import { chip } from '../../lectures/ui'
import { fetchScript } from '../api'
import type { ForcedResult, ScriptView } from '../types'

type Hard = NonNullable<ForcedResult['hardQuestions']>
const SHOWN = 3

// D-225: chỉ hiện 3 câu sai nhiều nhất (máy chủ đã xếp giảm dần), còn lại mở bằng nút để khỏi phải cuộn tới nút làm lại.
export function HardList({ attemptId, items }: { attemptId: number; items: Hard }) {
  const [all, setAll] = useState(false)
  return (
    <div className="flex w-full flex-col gap-2 text-left">
      <ul aria-label="Câu sai nhiều" className="flex flex-col gap-2">
        {(all ? items : items.slice(0, SHOWN)).map((h) => <HardRow key={h.questionId} attemptId={attemptId} item={h} />)}
      </ul>
      {items.length > SHOWN && (
        <button type="button" aria-expanded={all} onClick={() => setAll(!all)} className="min-h-[44px] self-center px-3 text-sm font-black text-brand-strong underline">{all ? 'Thu gọn' : `Xem tất cả (${items.length})`}</button>
      )}
    </div>
  )
}

// Một câu sai nhiều kèm nút xem script (chỉ bài Nghe).
function HardRow({ attemptId, item }: { attemptId: number; item: Hard[number] }) {
  const [script, setScript] = useState<ScriptView | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)
  async function open() {
    setBusy(true)
    setError(null)
    try {
      setScript(await fetchScript(attemptId, item.questionId))
    } catch (e) {
      setError(e instanceof ApiError ? e.message : 'Không tải được script, thử lại.')
    } finally {
      setBusy(false)
    }
  }
  return (
    <li className="flex flex-col gap-2 rounded-lg border-[1.5px] border-line bg-surface p-4">
      <p className="text-base font-black text-ink">{item.prompt}</p>
      <div className="flex flex-wrap items-center justify-between gap-2">
        <span className={`${chip} bg-danger-bg text-danger-fg`}>Sai {item.wrongCount} lần</span>
        {item.hasScript === false ? null : script ? (
          <button type="button" onClick={() => setScript(null)} className="text-sm font-black text-brand-strong underline">Đóng script</button>
        ) : (
          <button type="button" disabled={busy} onClick={() => void open()} className="text-sm font-black text-brand-strong underline disabled:opacity-60">Xem script</button>
        )}
      </div>
      {error && <p role="alert" className="rounded-md bg-danger-bg px-3 py-2 text-sm font-bold text-danger">{error}</p>}
      {script &&
        (script.html ? (
          // html đã được máy chủ làm sạch.
          <div className="text-base font-semibold text-ink" dangerouslySetInnerHTML={{ __html: script.html }} />
        ) : (
          <p className="whitespace-pre-line text-base font-semibold text-ink">{script.text}</p>
        ))}
    </li>
  )
}
