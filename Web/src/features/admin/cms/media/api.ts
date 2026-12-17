import { useMutation, useQueryClient } from '@tanstack/react-query'
import { usePagedList } from '../../api'
import { send } from '../questions/api'

export type MediaKind = 'IMAGE' | 'AUDIO' | 'VIDEO' | 'YOUTUBE'

export interface LibraryItem {
  id: number
  code: string
  kind: MediaKind
  mime: string | null
  originalName: string | null
  sizeBytes: number | null
  width: number | null
  height: number | null
  durationMs: number | null
  youtubeId: string | null
  sourceUrl: string | null
  createdAt: string
  url: string | null
}

export interface ExternalLink {
  url: string
  name?: string
  durationSec?: number
}

const KEY = 'cms-media'

// bulk-import-spec mục 5: thư viện media dùng chung để lấy mã M{id} cho file nhập.
export const useMediaLibrary = (params: { kind: string; q: string }, page: number) => usePagedList<LibraryItem>(KEY, '/admin/cms/media', params, page)

export function useMediaWrite<A, R>(fn: (a: A) => Promise<R>) {
  const qc = useQueryClient()
  return useMutation({ mutationFn: fn, onSuccess: () => qc.invalidateQueries({ queryKey: ['admin', KEY] }) })
}

export const addExternal = (body: ExternalLink) => send<LibraryItem>('POST', '/media/external', body)

// FR-ADM-02: đổi tên hiển thị trong thư viện (1..200 ký tự); mã M{id} không đổi.
export const renameMedia = (id: number, name: string) => send<LibraryItem>('PATCH', `/media/${id}`, { name })
