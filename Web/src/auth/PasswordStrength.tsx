// SEC-01: báo độ mạnh mật khẩu khi đặt mật khẩu mới. Chỉ gợi ý, không chặn: quy tắc bắt buộc vẫn là ≥ 8 ký tự.
const LEVELS = [
  { label: 'Yếu', bar: 'bg-danger', text: 'text-danger' },
  { label: 'Trung bình', bar: 'bg-reward-fg', text: 'text-reward-fg' },
  { label: 'Mạnh', bar: 'bg-brand', text: 'text-brand-strong' },
] as const

export function passwordLevel(pw: string): 0 | 1 | 2 {
  if (pw.length < 8) return 0
  const kinds = [/[a-z]/, /[A-Z]/, /\d/, /[^A-Za-z0-9]/].filter((r) => r.test(pw)).length
  if (pw.length >= 12 && kinds >= 3) return 2
  return kinds >= 2 || pw.length >= 12 ? 1 : 0
}

export function PasswordStrength({ value }: { value: string }) {
  if (!value) return null
  const level = passwordLevel(value)
  const l = LEVELS[level]
  return (
    <div className="flex items-center gap-3" aria-live="polite">
      <div className="flex flex-1 gap-1.5" aria-hidden="true">
        {LEVELS.map((_, i) => (
          <span key={i} className={`h-1.5 flex-1 rounded-full ${i <= level ? l.bar : 'bg-line'}`} />
        ))}
      </div>
      <p className={`text-sm font-extrabold ${l.text}`}>Độ mạnh: {l.label}</p>
    </div>
  )
}
