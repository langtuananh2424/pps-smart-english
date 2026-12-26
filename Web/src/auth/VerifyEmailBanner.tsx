import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { api } from '../lib/api'
import { ResendVerification } from './ResendVerification'

const KEY = 'pps-verify-banner-closed'
const SNOOZE_MS = 7 * 24 * 3600 * 1000 // đóng thì ẩn 7 ngày rồi nhắc lại, vì email chưa xác thực vẫn cần làm

const snoozed = () => {
  try {
    return Date.now() - Number(localStorage.getItem(KEY) ?? 0) < SNOOZE_MS
  } catch {
    return false
  }
}

// Dải nhắc trong khung app; không chặn dùng app. Dùng chung query ['me'] với trang chủ.
export function VerifyEmailBanner() {
  const me = useQuery({ queryKey: ['me'], queryFn: () => api<{ displayName: string; email?: string | null; emailVerified?: boolean }>('/me') })
  const [closed, setClosed] = useState(snoozed)
  // D-208: tài khoản không có email thì không có gì để xác thực
  if (me.data?.emailVerified !== false || me.data.email === null || closed) return null
  const close = () => {
    try {
      localStorage.setItem(KEY, String(Date.now()))
    } catch {
      // chế độ riêng tư chặn storage: vẫn ẩn trong phiên này
    }
    setClosed(true)
  }
  return (
    <div role="status" className="mb-5 flex flex-wrap items-center gap-x-4 gap-y-2 rounded-md bg-brand-soft px-4 py-3 text-sm font-bold text-brand-ink">
      <span className="min-w-0 flex-1">Xác thực email để bảo vệ tài khoản và nhận thông báo từ PPS.</span>
      <div className="flex items-center gap-2">
        <ResendVerification className="min-h-10 rounded-sm border-2 border-brand px-4 font-extrabold text-brand-strong" />
        <button type="button" aria-label="Đóng thông báo" onClick={close} className="grid size-10 place-items-center rounded-full text-lg font-black text-brand-strong hover:bg-surface">
          ×
        </button>
      </div>
    </div>
  )
}
