import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { ApiError, api, postJson, rawFetch } from '../../../../lib/api'
import { importTemplateTypes } from '../../../exercises/questionTypes'
import { uploadRefs, type Picked } from './mediaFiles'

// FR-ADM-02, D-133: nhập hàng loạt câu hỏi; hình dạng khớp ImportDtos của backend.
export interface RowError {
  field: string | null
  message: string
}
export interface Duplicate {
  scope: 'FILE' | 'BANK' | 'TOPIC'
  questionId: number | null
  bankId: number | null
  bankTitle: string | null
  line: number | null
}
export type RowKind = 'PART' | 'GROUP' | 'QUESTION'
export type RowAction = 'CREATE' | 'UPDATE' | 'SKIP'
export interface PreviewRow {
  sheet: string
  line: number
  type: string | null
  prompt: string | null
  valid: boolean
  errors: RowError[]
  duplicates: Duplicate[]
  question: unknown
  kind: RowKind
  key: string | null
  action: RowAction
  ref: string
}
export interface PreviewResult {
  source: 'PASTE' | 'EXCEL' | 'WORD' | 'JSON'
  total: number
  valid: number
  invalid: number
  rows: PreviewRow[]
  warnings: string[]
  created: number
  updated: number
  skipped: number
  // Gói pps-bank/1: gửi lại nguyên khi xác nhận nhập file.
  pkg: unknown
  // Tên file ghi trong Excel mà chưa có mã media (D-252).
  mediaFiles?: string[]
}
export interface SkippedRow {
  line: number
  errors: RowError[]
  ref: string | null
}
export interface ImportResult {
  batchId: number
  imported: number
  skipped: SkippedRow[]
  created: number
  updated: number
  unchanged: number
}
export interface BatchView {
  id: number
  bankId: number
  userId: number
  source: string
  status: string
  questionCount: number
  createdAt: string
  undoneAt: string | null
  updatedCount: number
}
export interface UndoResult {
  batchId: number
  deleted: number
  archived: number
  restored: number
  keptUpdated: number
}
export type ImportMode = 'ALL_OR_NOTHING' | 'SKIP_INVALID'
export type ImportInput = { kind: 'PASTE'; text: string } | { kind: 'EXCEL'; file: File } | { kind: 'JSON'; file: File }
// Dán nhanh gửi lại từng câu; nhập file gửi lại cả gói kèm ref các mục người dùng bỏ.
export type ConfirmBody =
  | { source: string; mode: ImportMode; rows: { line: number; question: unknown }[] }
  | { source: Exclude<PreviewResult['source'], 'PASTE'>; mode: ImportMode; pkg: unknown; skip: string[] }

export const MAX_FILE_BYTES = 2 * 1024 * 1024
const base = (bankId: string) => `/admin/cms/banks/${bankId}`

export const previewImport = (bankId: string, input: ImportInput, media?: Record<string, number>) => {
  const form = new FormData()
  if (input.kind === 'PASTE') form.set('text', input.text)
  else form.set('file', input.file)
  if (media) form.set('media', new Blob([JSON.stringify(media)], { type: 'application/json' }))
  return api<PreviewResult>(`${base(bankId)}/imports/preview`, { method: 'POST', body: form })
}

// D-252: chỉ tải lên file mà Excel nhắc tới, rồi kiểm tra lại kèm mã của chúng.
export async function previewWithMedia(bankId: string, input: ImportInput, picked: Picked[], onStatus: (s: string) => void) {
  const first = await previewImport(bankId, input)
  if (!first.mediaFiles?.length || !picked.length) return first
  const ids = await uploadRefs(first.mediaFiles, picked, onStatus)
  return Object.keys(ids).length ? previewImport(bankId, input, ids) : first
}

export const confirmImport = (bankId: string, body: ConfirmBody) => postJson<ImportResult>(`${base(bankId)}/imports`, body)

const historyKey = (bankId: string) => ['admin', 'cms', 'import-history', bankId]

export const useImportHistory = (bankId: string) =>
  useQuery({ queryKey: historyKey(bankId), queryFn: () => api<BatchView[]>(`${base(bankId)}/imports`) })

export function useUndoImport(bankId: string) {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: (batchId: number) => api<UndoResult>(`/admin/cms/imports/${batchId}/undo`, { method: 'POST' }),
    onSuccess: () => qc.invalidateQueries({ queryKey: historyKey(bankId) }),
  })
}

export const useConfirmImport = (bankId: string) => {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: (v: ConfirmBody) => confirmImport(bankId, v),
    onSuccess: () => qc.invalidateQueries({ queryKey: historyKey(bankId) }),
  })
}

// Phản hồi không phải JSON (markdown, xlsx): `api` không đọc được nên gọi thô, vẫn kèm Bearer.
async function rawGet(path: string): Promise<Response> {
  const res = await rawFetch(path)
  if (!res.ok) throw new ApiError(res.status, 'UNKNOWN', res.status === 403 ? 'Bạn không có quyền thực hiện thao tác này.' : 'Không tải được, vui lòng thử lại.')
  return res
}

export const fetchGuide = () => rawGet('/admin/cms/import/guide').then((r) => r.text())

export function saveBlob(blob: Blob, filename: string) {
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = filename
  a.click()
  URL.revokeObjectURL(url)
}

// Danh sách file mẫu lấy từ danh mục dạng câu (importTemplate=true).
export const TEMPLATE_TYPES: { type: string; label: string }[] = [
  { type: '', label: 'Tất cả dạng' },
  ...importTemplateTypes().map((t) => ({ type: t.code, label: t.label })),
]

export async function downloadTemplate(type: string, format: 'xlsx' | 'docx') {
  const res = await rawGet(`/admin/cms/import/templates.${format}${type ? `?type=${type}` : ''}`)
  saveBlob(await res.blob(), `mau-nhap-${type ? type.toLowerCase() : 'tat-ca'}.${format}`)
}

// Xuất cả bộ theo mẫu Excel mới; BE tự gán mã Q{id} cho câu chưa có khóa để nhập lại cập nhật được.
export async function exportBank(bankId: string) {
  const res = await rawGet(`${base(bankId)}/export.xlsx`)
  saveBlob(await res.blob(), `bo-cau-hoi-${bankId}.xlsx`)
}

// BE không có file báo cáo lỗi: tự xuất CSV (BOM để Excel đọc đúng tiếng Việt).
export function errorReportCsv(rows: { line: number; sheet?: string; errors: RowError[] }[]) {
  const cell = (s: string) => `"${s.replace(/"/g, '""')}"`
  const lines = rows.flatMap((r) => r.errors.map((e) => [String(r.line), r.sheet ?? '', e.field ?? '', e.message].map(cell).join(',')))
  return '﻿' + ['Dòng,Sheet,Cột,Lỗi', ...lines].join('\r\n')
}
