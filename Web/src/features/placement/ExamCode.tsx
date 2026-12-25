import { useState } from 'react'
import { pillNeutral } from '../practice/questions/ui'

export function ExamCode({ code, purpose }: { code: string; purpose: string }) {
  const [copied, setCopied] = useState<boolean | null>(null)
  const copy = () => Promise.resolve(navigator.clipboard?.writeText(code) ?? Promise.reject()).then(() => setCopied(true), () => setCopied(false))
  return (
    <section aria-label="Mã dự thi" className="mx-auto flex w-full max-w-2xl flex-col items-center gap-2 rounded-lg border border-line-brand bg-surface p-5 text-center">
      <h2 className="text-[13px] font-extrabold text-brand-strong">MÃ DỰ THI</h2>
      <p className="break-all text-3xl font-black tracking-widest text-ink">{code}</p>
      <p className="text-sm font-semibold text-ink-secondary">Lưu lại mã này để vào thi {purpose} trên máy khác.</p>
      <button type="button" onClick={() => void copy()} className={pillNeutral}>Chép mã</button>
      <p role="status" className="text-sm font-bold text-ink-secondary">{copied == null ? '' : copied ? 'Đã chép.' : 'Không chép được, hãy chép tay.'}</p>
    </section>
  )
}
