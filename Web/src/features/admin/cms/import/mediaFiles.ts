import { ApiError } from '../../../../lib/api'
import { uploadMedia } from '../media/uploadMedia'

// D-252: Excel ghi tên file hoặc đường dẫn tương đối; người soạn chọn file hoặc cả thư mục, hệ thống tự ghép và tải lên.
export interface Picked {
  path: string
  file: File
}

// Theo đuôi file: Windows trả audio/x-m4a, audio/x-wav hoặc bỏ trống, máy chủ chỉ nhận các loại dưới đây.
const MIME: Record<string, string> = {
  jpg: 'image/jpeg', jpeg: 'image/jpeg', png: 'image/png', webp: 'image/webp', gif: 'image/gif',
  mp3: 'audio/mpeg', m4a: 'audio/mp4', wav: 'audio/wav', ogg: 'audio/ogg', mp4: 'video/mp4',
}
const mimeOf = (name: string) => MIME[name.split('.').pop()!.toLowerCase()]

export const toPicked = (files: Iterable<File>): Picked[] => Array.from(files, (file) => ({ path: file.webkitRelativePath || file.name, file }))
export const mediaOnly = (picked: Picked[]) => picked.filter((p) => mimeOf(p.file.name))
export const officeIn = (picked: Picked[]) => picked.filter((p) => /\.(xlsx|docx)$/i.test(p.file.name) && !p.file.name.startsWith('~$'))

// macOS lưu tên tiếng Việt dạng tổ hợp (NFD), Excel gõ dạng dựng sẵn (NFC).
const norm = (s: string) => s.normalize('NFC').trim().replace(/\\/g, '/').replace(/^(\.?\/)+/, '').toLowerCase()

// Ưu tiên đúng đường dẫn tính từ thư mục đã chọn, rồi tới phần đuôi đường dẫn; file chọn lẻ không có thư mục thì so tên.
export function matchFile(ref: string, picked: Picked[]): Picked | null {
  const want = norm(ref)
  const paths = picked.map((p) => ({ p, path: norm(p.path) }))
  const exact = paths.filter(({ path }) => path === want || path.slice(path.indexOf('/') + 1) === want)
  const loose = paths.filter(({ path }) => path.endsWith(`/${want}`) || (!path.includes('/') && path === want.split('/').pop()))
  const found = exact.length ? exact : loose
  if (found.length > 1) throw new ApiError(400, 'media_ambiguous', `Có ${found.length} file khớp "${ref}". Ghi rõ thư mục trong Excel.`)
  return found[0]?.p ?? null
}

// Kiểm tra lại không tải lên lần nữa. Theo chính File: thư mục khác có thể trùng cả đường dẫn, cỡ và giờ sửa.
const uploaded = new WeakMap<File, number>()

export async function uploadRefs(refs: string[], picked: Picked[], onStatus: (s: string) => void): Promise<Record<string, number>> {
  const matched = refs.flatMap((ref) => {
    const hit = matchFile(ref, picked)
    return hit ? [{ ref, ...hit }] : []
  })
  // File chọn lẻ không có thư mục: bai1/a.png và bai2/a.png không được cùng nhận một a.png.
  for (const m of matched) {
    const other = matched.find((o) => o.file === m.file && norm(o.ref) !== norm(m.ref) && [o.ref, m.ref].every((r) => norm(r).includes('/')))
    if (other && !m.path.includes('/')) throw new ApiError(400, 'media_ambiguous', `"${m.ref}" và "${other.ref}" cùng khớp file ${m.path}. Hãy chọn cả thư mục.`)
  }
  const ids: Record<string, number> = {}
  for (const [i, { ref, path, file }] of matched.entries()) {
    const label = `Đang tải file ${i + 1}/${matched.length}`
    onStatus(label)
    let id = uploaded.get(file)
    if (id === undefined) {
      try {
        id = await uploadMedia(new File([file], file.name, { type: mimeOf(file.name) }), (pct) => onStatus(`${label} (${pct}%)`))
      } catch (e) {
        throw new ApiError(e instanceof ApiError ? e.status : 0, 'upload_failed', `${path}: ${e instanceof ApiError ? e.message : 'tải lên thất bại, vui lòng thử lại.'}`)
      }
      uploaded.set(file, id)
    }
    ids[ref] = id
  }
  return ids
}
