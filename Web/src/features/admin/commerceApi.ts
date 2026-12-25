import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '../../lib/api'
import { useCursorList, usePagedList } from './api'

export type ProductType = 'LEVEL' | 'AI_ADDON'
export type ProductStatus = 'ACTIVE' | 'INACTIVE'

export interface AdminProduct {
  id: number
  type: ProductType
  name: string
  priceVnd: number
  accessDays: number | null
  aiQuota: number | null
  status: ProductStatus
  levelIds: number[]
  /** Đã có đơn hoặc link dùng gói: không đổi được thời hạn, lượt AI. */
  inUse: boolean
  includedCourseIds?: number[]
  choiceCourseIds?: number[]
  choiceMax?: number
}

export interface LevelOption {
  deliveryMode?: string
  levelId: number
  levelTitle: string
  levelStatus: string
  courseId: number
  courseTitle: string
  courseStatus: string
  aiPeriod: 'WEEK' | 'MONTH'
  aiPeriodQuota: number
}

export interface ProductCreate {
  type: ProductType
  name: string
  priceVnd: number
  accessDays?: number
  aiQuota?: number
  levelIds?: number[]
}
export type ProductPatch = Partial<Pick<AdminProduct, 'name' | 'priceVnd' | 'accessDays' | 'aiQuota' | 'status'>>

export interface ActivationLink {
  id: number
  productId: number
  productName: string
  maxUses: number
  usedCount: number
  expiresAt: string
  revokedAt: string | null
  note: string | null
  createdAt: string
}
export interface LinkProductOption {
  id: number
  name: string
  type: ProductType
  accessDays: number | null
  aiQuota: number | null
}
export interface Redemption {
  id: number
  userId: number
  email: string
  displayName: string | null
  redeemedAt: string
}

export interface Dashboard {
  from: string
  to: string
  timezone: string
  generatedAt: string
  users: { registered: number; verified: number; daily: { date: string; registered: number; verified: number }[] }
  conversion: { cohortSize: number; paidUsers: number; paidRatePercent: number | null; activationLinkUsers: number }
  revenue: {
    totalVnd: number
    products: { productId: number; name: string; type: ProductType; unitsSold: number; revenueVnd: number }[]
    daily: { date: string; revenueVnd: number }[]
  }
  aiCost: {
    totalUsd: number
    totalVnd: number | null
    usdVndRate: number | null
    inputTokens: number
    outputTokens: number
    cacheReadTokens: number
    cacheWriteTokens: number
    kinds: { kind: string; jobs: number; costUsd: number; costVnd: number | null }[]
  }
}

// FR-ADM-03: report.view.
export const useDashboard = (from: string, to: string) =>
  useQuery({
    queryKey: ['admin', 'dashboard', from, to],
    queryFn: () => api<Dashboard>(`/admin/reports/dashboard?from=${from}&to=${to}`),
    retry: false,
  })

// FR-COM-07: product.manage.
export const useProducts = () => useQuery({ queryKey: ['admin', 'products'], queryFn: () => api<AdminProduct[]>('/admin/products') })
export const useLevelOptions = () =>
  useQuery({ queryKey: ['admin', 'level-options'], queryFn: () => api<LevelOption[]>('/admin/products/level-options') })

// FR-COM-04: activation.manage.
export const useActivationLinks = (q: string, page: number) => usePagedList<ActivationLink>('activation-links', '/admin/activation-links', { q }, page)
export const useLinkProductOptions = () =>
  useQuery({ queryKey: ['admin', 'link-product-options'], queryFn: () => api<LinkProductOption[]>('/admin/activation-links/product-options') })
export const useActivationLink = (id: string) =>
  useQuery({ queryKey: ['admin', 'activation-link', id], queryFn: () => api<ActivationLink>(`/admin/activation-links/${id}`), retry: false })
export const useRedemptions = (id: string, enabled: boolean) =>
  useCursorList<Redemption>(`activation-link-redemptions-${id}`, `/admin/activation-links/${id}/redemptions`, {}, 20, enabled)

// Lý do (nếu có) vào X-Audit-Reason, mã hóa phần trăm vì header không nhận tiếng Việt thô (FR-ADM-05).
const send = <T>(method: string, path: string, body: unknown, reason?: string) =>
  api<T>(path, {
    method,
    headers: reason ? { 'X-Audit-Reason': encodeURIComponent(reason) } : undefined,
    body: body === undefined ? undefined : JSON.stringify(body),
  })

export const commerceWrites = {
  createProduct: (body: ProductCreate, reason?: string) => send<AdminProduct>('POST', '/admin/products', body, reason),
  patchProduct: (id: number, body: ProductPatch, reason: string) => send<AdminProduct>('PATCH', `/admin/products/${id}`, body, reason),
  setBonus: (id: number, body: { includedCourseIds: number[]; choiceCourseIds: number[]; choiceMax: number }, reason: string) =>
    send<AdminProduct>('PUT', `/admin/products/${id}/bonus`, body, reason),
  createLink: (body: { productId: number; maxUses: number; expiresAt: string; note?: string }, reason?: string) =>
    send<{ id: number; url: string }>('POST', '/admin/activation-links', body, reason),
  revokeLink: (id: number, reason: string) => send<{ id: number; revokedAt: string }>('POST', `/admin/activation-links/${id}/revoke`, undefined, reason),
}

// Ghi xong làm mới mọi dữ liệu quản trị liên quan (danh sách gói, link, chi tiết).
export function useCommerceWrite<T>() {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: (call: () => Promise<T>) => call(),
    onSuccess: () => qc.invalidateQueries({ queryKey: ['admin'] }),
  })
}

export type LinkState = 'ACTIVE' | 'REVOKED' | 'EXPIRED' | 'USED_UP'
export const linkState = (l: ActivationLink, now = Date.now()): LinkState =>
  l.revokedAt ? 'REVOKED' : Date.parse(l.expiresAt) <= now ? 'EXPIRED' : l.usedCount >= l.maxUses ? 'USED_UP' : 'ACTIVE'
