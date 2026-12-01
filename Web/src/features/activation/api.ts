import { useMutation, useQuery } from '@tanstack/react-query'
import { api } from '../../lib/api'

// FR-COM-04. Preview công khai: mã sai, hết hạn, thu hồi đều là 404 như nhau (không dò được mã).
export interface LinkPreview {
  productName: string
  productType: string
  accessDays: number | null
  aiQuota: number | null
}
export interface Redeemed {
  productName: string
  expiresAt?: string
}

const path = (token: string) => `/activation-links/${encodeURIComponent(token)}`

export const useLinkPreview = (token: string) => useQuery({ queryKey: ['activation-link', token], queryFn: () => api<LinkPreview>(path(token)) })

export const useRedeem = (token: string) => useMutation({ mutationFn: () => api<Redeemed>(`${path(token)}/redeem`, { method: 'POST' }) })
