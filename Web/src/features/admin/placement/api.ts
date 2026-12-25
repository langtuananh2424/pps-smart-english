import { useQuery } from '@tanstack/react-query'
import { api } from '../../../lib/api'
import type { PlacementKind, PlacementResult } from '../../placement/types'
import { usePagedList } from '../api'

// FR-ADM-06 (D-262): quyền student.view hoặc placement.grade.
export interface PlacementRow {
  id: number
  fullName: string | null
  phoneMasked: string | null
  testId: number
  testTitle: string
  kind: PlacementKind
  guest: boolean
  status: 'IN_PROGRESS' | 'SUBMITTED'
  startedAt: string
  submittedAt: string | null
  overallBand: number | null
  overallLevel: PlacementResult['overallLevel']
}
export type PlacementDetail = Omit<PlacementRow, 'phoneMasked'> & { phone: string | null; skills: PlacementResult['skills'] | null }
export type PlacementFilters = { q: string; testId: string; status: string }

const BASE = '/admin/placement/results'
export const usePlacementRows = (f: PlacementFilters, page: number) => usePagedList<PlacementRow>('placement-results', BASE, f, page)
export const usePlacementResultTests = () =>
  useQuery({ queryKey: ['admin', 'placement-result-tests'], queryFn: () => api<{ id: number; title: string }[]>(`${BASE}/tests`) })
export const usePlacementDetail = (id: string) =>
  useQuery({ queryKey: ['admin', 'placement-result', id], queryFn: () => api<PlacementDetail>(`${BASE}/${id}`), retry: false })
