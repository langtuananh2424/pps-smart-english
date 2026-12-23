import { useQuery } from '@tanstack/react-query'
import { api, ApiError, postJson } from '../../lib/api'
import { toItems } from '../practice/api'
import type { Answers } from '../practice/types'
import type { MyPlacement, PlacementResult, PlacementTest, Started, Submitted } from './types'

// Khách xác thực lượt bằng header này (token chỉ nhận một lần lúc bắt đầu); học viên dùng Bearer.
const withToken = (token?: string): RequestInit => ({ headers: token ? { 'X-Placement-Token': token } : {} })

export const startPlacement = (testId: number) => postJson<Started>('/placement/attempts', { testId })
// Nạp một lần mỗi phiên trang: khách bị giới hạn số lần xem theo IP.
export const usePlacementTests = (enabled: boolean) =>
  useQuery({
    queryKey: ['placement', 'tests'],
    queryFn: ({ signal }) => api<PlacementTest[]>('/placement/tests', { signal }),
    enabled,
    staleTime: Infinity,
    refetchOnWindowFocus: false,
    retry: false,
  })
export const fetchMine = () => api<MyPlacement>('/me/placement')
export const useMyPlacement = (enabled: boolean) => useQuery({ queryKey: ['me', 'placement'], queryFn: fetchMine, enabled, retry: false })

export const saveDraft = (id: number, answers: Answers, token?: string) =>
  api<{ remainingSec: number }>(`/placement/attempts/${id}/draft`, {
    ...withToken(token),
    method: 'PUT',
    body: JSON.stringify({ answers: toItems(answers) }),
  })

export const submitPlacement = (id: number, answers: Answers, token?: string) =>
  api<Submitted>(`/placement/attempts/${id}/submit`, {
    ...withToken(token),
    method: 'POST',
    body: JSON.stringify({ answers: toItems(answers) }),
  })

export const claimPlacement = (id: number, token?: string) =>
  api<PlacementResult>(`/placement/attempts/${id}/claim`, { ...withToken(token), method: 'POST' })

// Lỗi mạng (fetch ném TypeError) khác lỗi do server trả: chỉ lỗi mạng mới chờ có mạng rồi gửi lại.
export const isNetworkError = (e: unknown) => !(e instanceof ApiError)
