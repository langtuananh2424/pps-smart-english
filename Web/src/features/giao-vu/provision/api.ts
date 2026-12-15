import { useMutation, useQuery } from '@tanstack/react-query'
import { api, ApiError, postJson, rawFetch } from '../../../lib/api'

// FR-CLS-08, D-206: hình dạng khớp ProvisionDtos của backend.
export type Delivery = 'INVITE' | 'TEMP_PASSWORD'
export type Mode = 'ALL_OR_NOTHING' | 'SKIP_INVALID'
// D-208: tên đăng nhập bắt buộc, email không bắt buộc.
export interface StudentRow {
  row: number
  username: string
  email: string
  fullName: string
  dateOfBirth: string
}
export interface BatchSettings {
  courseId: number
  accessUntil: string
  classId: number | null
  delivery: Delivery
  mode: Mode
  reissuePending: boolean
}
export interface RowResult {
  row: number
  username: string | null
  email: string | null
  fullName: string
  status: 'NEW' | 'EXISTING' | 'UNCHANGED' | 'ERROR'
  access: 'CREATED' | 'EXTENDED' | 'UNCHANGED' | null
  placement: 'PLACE' | 'ALREADY' | 'NONE' | null
  credential: 'INVITE' | 'TEMP_PASSWORD' | 'NONE' | null
  tempPassword: string | null
  error: string | null
}
export interface Summary {
  total: number
  created: number
  reused: number
  unchanged: number
  errors: number
  placed: number
  credentials: number
}
export interface CheckResult {
  summary: Summary
  rows: RowResult[]
  batchError: string | null
  written: boolean
}
export interface CourseOption {
  id: number
  title: string
  deliveryMode: 'SELF_PACED' | 'CLASS_BASED'
}

const B = '/admin/student-accounts'
export const MAX_FILE_BYTES = 2 * 1024 * 1024
export const MAX_ROWS = 500

export const useProvisionCourses = () => useQuery({ queryKey: ['admin', 'provision-courses'], queryFn: () => api<CourseOption[]>(`${B}/courses`) })

export const previewFile = (file: File) => {
  const form = new FormData()
  form.set('file', file)
  return api<{ rows: StudentRow[]; warnings: string[] }>(`${B}/preview`, { method: 'POST', body: form })
}

type Body = BatchSettings & { rows: StudentRow[] }
export const useCheck = () => useMutation({ mutationFn: (b: Body) => postJson<CheckResult>(`${B}/check`, b) })
export const useConfirm = () => useMutation({ mutationFn: (b: Body) => postJson<CheckResult>(B, b) })

// D-208: cấp lại mật khẩu tạm cho học viên (thường là tài khoản không có email). Mật khẩu chỉ trả về một lần.
export interface PasswordReset {
  username: string
  displayName: string | null
  tempPassword: string
  expiresAt: string
}
export const useResetTempPassword = () =>
  useMutation({ mutationFn: (username: string) => postJson<PasswordReset>(`${B}/reset-password`, { username }) })

// File xlsx không đọc bằng `api` được nên gọi thô, vẫn kèm Bearer.
export async function downloadTemplate() {
  const res = await rawFetch(`${B}/template.xlsx`)
  if (!res.ok) throw new ApiError(res.status, 'UNKNOWN', res.status === 403 ? 'Bạn không có quyền thực hiện thao tác này.' : 'Không tải được file mẫu, vui lòng thử lại.')
  saveBlob(await res.blob(), 'mau-nhap-hoc-vien.xlsx')
}

export function saveBlob(blob: Blob, filename: string) {
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = filename
  a.click()
  URL.revokeObjectURL(url)
}

// Mật khẩu tạm chỉ trả một lần: giáo vụ tải về ngay để phát cho học viên. BOM để Excel đọc đúng tiếng Việt.
export function credentialsCsv(rows: RowResult[]) {
  const cell = (s: string) => `"${s.replace(/"/g, '""')}"`
  const lines = rows.filter((r) => r.tempPassword).map((r) => [r.fullName ?? '', r.username ?? '', r.tempPassword ?? ''].map(cell).join(','))
  return '﻿' + ['Họ và tên,Tên đăng nhập,Mật khẩu tạm', ...lines].join('\r\n')
}
