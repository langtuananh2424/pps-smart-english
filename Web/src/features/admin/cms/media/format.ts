import type { LibraryItem, MediaKind } from './api'

export const KIND_LABEL: Record<MediaKind, string> = { IMAGE: 'Ảnh', AUDIO: 'Audio', VIDEO: 'Video', YOUTUBE: 'YouTube' }

export const youtubeWatch = (id: string) => `https://www.youtube.com/watch?v=${id}`
export const youtubeThumb = (id: string) => `https://i.ytimg.com/vi/${id}/mqdefault.jpg`

const size = (b: number) => (b >= 1024 * 1024 ? `${(b / 1024 / 1024).toFixed(1)} MB` : `${Math.max(1, Math.round(b / 1024))} KB`)

const duration = (ms: number) => {
  const s = Math.round(ms / 1000)
  return `${Math.floor(s / 60)}:${String(s % 60).padStart(2, '0')}`
}

// Một dòng thông tin ngắn: kích thước ảnh, độ dài audio/video, dung lượng.
export function details(m: LibraryItem): string {
  const parts: string[] = []
  if (m.width && m.height) parts.push(`${m.width}×${m.height}`)
  if (m.durationMs) parts.push(duration(m.durationMs))
  if (m.sizeBytes) parts.push(size(m.sizeBytes))
  return parts.join(' · ') || '—'
}

export const isYoutubeUrl = (raw: string) => {
  try {
    const host = new URL(raw.trim()).hostname.toLowerCase()
    return host === 'youtu.be' || host === 'youtube.com' || host.endsWith('.youtube.com')
  } catch {
    return false
  }
}

// Tải lên theo loại tệp; video chỉ nhận mp4 (D-156).
export const uploadKind = (file: File): 'IMAGE' | 'AUDIO' | 'VIDEO' | null =>
  file.type.startsWith('image/') ? 'IMAGE' : file.type.startsWith('audio/') ? 'AUDIO' : file.type === 'video/mp4' ? 'VIDEO' : null
