import { useQueryClient } from '@tanstack/react-query'
import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react'
import { syncGuestQa } from '../features/qa/sync'
import { api, postJson, refreshSession, setAccessToken, setSessionLostHandler, type AuthResponse, type SessionUser } from '../lib/api'

interface AuthState {
  user: SessionUser | null
  loading: boolean
  signedOut: boolean
  // Thông báo cho trang đăng nhập sau khi tự đăng xuất (ví dụ vừa xóa tài khoản).
  signOutNotice?: string
  login: (identifier: string, password: string) => Promise<void>
  register: (account: NewAccount, consent: Consent) => Promise<void>
  loginWithGoogle: (idToken: string, consent?: Consent) => Promise<void>
  logout: (notice?: string) => Promise<void>
  completeSetup: (path: string, body: unknown) => Promise<void>
  setDisplayName: (name: string) => void
}

// Phần chấp thuận gửi kèm khi tạo tài khoản (consentPayload).
type Consent = { dateOfBirth: string; termsAccepted?: boolean; guardianConsent?: boolean }

// D-208: tên đăng nhập bắt buộc, email không bắt buộc.
export type NewAccount = { username: string; email?: string; password: string; displayName: string }

const AuthContext = createContext<AuthState | null>(null)

export function AuthProvider({ children }: { children: ReactNode }) {
  const qc = useQueryClient()
  const [user, setUser] = useState<SessionUser | null>(null)
  const [loading, setLoading] = useState(true)
  const [signedOut, setSignedOut] = useState(false)
  const [signOutNotice, setSignOutNotice] = useState<string>()

  useEffect(() => {
    setSessionLostHandler(() => {
      qc.clear()
      setSignedOut(false)
      setUser(null)
    })
    refreshSession()
      .then((a) => setUser(a.user))
      .catch(() => setUser(null))
      .finally(() => setLoading(false))
  }, [qc])

  // Đăng nhập, đăng ký và Google cùng trả AuthResponse.
  const start = useCallback(async (path: string, body: unknown) => {
    const a = await postJson<AuthResponse>(path, body)
    setAccessToken(a.accessToken)
    qc.removeQueries({ queryKey: ['me'] })
    // Xong trước khi vào app để trang Khóa học không đọc Q&A cũ.
    await syncGuestQa()
    setSignOutNotice(undefined)
    setSignedOut(false)
    setUser(a.user)
  }, [qc])
  const login = useCallback((identifier: string, password: string) => start('/auth/login', { identifier, password }), [start])
  const register = useCallback(
    (account: NewAccount, consent: Consent) => start('/auth/register', { ...account, ...consent }),
    [start],
  )
  const loginWithGoogle = useCallback((idToken: string, consent?: Consent) => start('/auth/oauth/google', { idToken, ...consent }), [start])
  // FR-AUTH-04: thiết lập tài khoản (đã đăng nhập hoặc qua link mời) cũng trả AuthResponse với phiên mới.
  const completeSetup = start

  const logout = useCallback(async (notice?: string) => {
    // Dù server lỗi vẫn xóa phiên phía client; đánh dấu signedOut để RequireAuth chuyển /dang-nhap sạch (không kẹp ?next).
    await api('/auth/logout', { method: 'POST' }).catch(() => {})
    setAccessToken(null)
    qc.clear()
    setSignOutNotice(notice)
    setSignedOut(true)
    setUser(null)
  }, [qc])

  // Đổi tên ở Hồ sơ: header và sidebar đọc từ phiên nên cập nhật tại đây.
  const setDisplayName = useCallback((displayName: string) => setUser((u) => (u ? { ...u, displayName } : u)), [])

  const value = useMemo(
    () => ({ user, loading, signedOut, signOutNotice, login, register, loginWithGoogle, logout, completeSetup, setDisplayName }),
    [user, loading, signedOut, signOutNotice, login, register, loginWithGoogle, logout, completeSetup, setDisplayName],
  )
  return <AuthContext value={value}>{children}</AuthContext>
}

export function useAuth() {
  const ctx = useContext(AuthContext)
  if (!ctx) throw new Error('useAuth phải nằm trong AuthProvider')
  return ctx
}

/** Như useAuth nhưng trả null khi nằm ngoài AuthProvider, cho component dùng được cả ở nơi không cần đăng nhập. */
export function useOptionalAuth() {
  return useContext(AuthContext)
}
