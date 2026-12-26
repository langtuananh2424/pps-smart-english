import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '../../../../lib/api'
import type { QaContentDto } from '../../../qa/useQaContent'

export type SelfLevel = 'MAT_GOC' | 'CO_BAN' | 'TRUNG_CAP' | 'KHA'
export interface BandRow { level: SelfLevel; band: number }
export interface QaConfig { content: QaContentDto; selfLevelBand: BandRow[]; customized: boolean; updatedAt: string | null }
export type QaConfigInput = Pick<QaConfig, 'content' | 'selfLevelBand'>

const PATH = '/admin/cms/qa'
const KEY = ['admin', 'cms', 'qa']

// #130, FR-GOAL-01 (cms.content): xem, lưu, khôi phục mặc định. Lưu xong làm mới chữ Q&A của học viên trong cùng phiên.
export const useQaConfig = () => useQuery({ queryKey: KEY, queryFn: () => api<QaConfig>(PATH), retry: false })

export function useQaConfigWrite() {
  const qc = useQueryClient()
  const done = (v: QaConfig) => {
    qc.setQueryData(KEY, v)
    return qc.invalidateQueries({ queryKey: ['qa', 'content'] })
  }
  return {
    save: useMutation({ mutationFn: (v: QaConfigInput) => api<QaConfig>(PATH, { method: 'PUT', body: JSON.stringify(v) }), onSuccess: done }),
    reset: useMutation({ mutationFn: () => api<QaConfig>(PATH, { method: 'DELETE' }), onSuccess: done }),
  }
}
