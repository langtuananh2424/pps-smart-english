import { createContext } from 'react'
import { matchPath } from 'react-router'

// AppShell cung cấp hàm mở "Cài đặt nhanh" cho màn làm bài (mobile không còn thanh tab để mở); null = không có chỗ mở.
export const QuickSettingsContext = createContext<(() => void) | null>(null)

// Màn có Player/khung làm bài: ẩn thanh tab mobile và banner xác thực email để học viên tập trung.
const FOCUS_ROUTES = ['/the-tu/:setId/luyen', '/bai-tap/:bankId', '/bai-tap/luyen-them/:attemptId', '/ielts/:bankId', '/viet/:questionId', '/noi/:questionId', '/lop/:classId/bai-giao/:assignmentId/lam-bai/:attemptId']
export const isFocusRoute = (pathname: string) => FOCUS_ROUTES.some((r) => matchPath(r, pathname))
