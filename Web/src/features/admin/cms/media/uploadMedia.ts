import { ApiError } from '../../../../lib/api'
import { uploadAudio, uploadImage, uploadVideo } from '../questions/upload'
import { uploadKind } from './format'

export const MEDIA_ACCEPT = 'image/jpeg,image/png,image/webp,image/gif,audio/*,video/mp4'

// Tải một tệp vào thư viện media theo loại, trả id.
export async function uploadMedia(file: File, onProgress: (pct: number) => void): Promise<number> {
  const kind = uploadKind(file)
  if (kind === 'IMAGE') return (await uploadImage(file)).id
  if (kind === 'AUDIO') return (await uploadAudio(file)).id
  if (kind === 'VIDEO') return (await uploadVideo(file, onProgress)).id
  throw new ApiError(400, 'upload_unsupported', `Không hỗ trợ tệp ${file.name}: chỉ nhận ảnh, audio hoặc video mp4.`)
}
