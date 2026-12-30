import { DropdownSelect } from '../../../../components/DropdownSelect'
import { useMutation, useQuery } from '@tanstack/react-query'
import { useRef, useState } from 'react'
import { WriteError } from '../../ui'
import { btnOutline, btnPrimary, inputCls, labelCls, Block } from '../staffForm'
import {
  MAX_FILE_BYTES,
  TEMPLATE_TYPES,
  downloadTemplate,
  exportBank,
  fetchGuide,
  previewWithMedia,
  type ImportInput,
  type PreviewResult,
} from './api'
import { MEDIA_ACCEPT } from '../media/uploadMedia'
import { mediaOnly, officeIn, toPicked, type Picked } from './mediaFiles'
import { PASTE_SAMPLE } from './samples'
import { pasteTypes } from '../../../exercises/questionTypes'

interface Props {
  bankId: string
  text: string
  onText: (t: string) => void
  media: Picked[]
  onMedia: (m: Picked[]) => void
  onPreview: (p: PreviewResult, input: ImportInput) => void
}

const tab = (on: boolean) =>
  `inline-flex min-h-11 items-center rounded-[8px] border px-3.5 text-[13px] font-bold md:min-h-9 ${on ? 'border-brand bg-subtle text-ink' : 'border-line bg-surface text-ink-secondary'}`

// Bước 1+2: chọn cách nhập rồi dán/tải lên; gửi xem trước, chưa ghi câu nào.
export function InputStep({ bankId, text, onText, media, onMedia, onPreview }: Props) {
  const fileRef = useRef<HTMLInputElement>(null)
  const mediaRef = useRef<HTMLInputElement>(null)
  const folderRef = useRef<HTMLInputElement>(null)
  const [status, setStatus] = useState('')
  const [mode, setMode] = useState<'PASTE' | 'EXCEL' | 'JSON'>('PASTE')
  const [file, setFile] = useState<File | null>(null)
  const [fileErr, setFileErr] = useState('')
  const [showGuide, setShowGuide] = useState(false)
  const [tplType, setTplType] = useState('')

  const guide = useQuery({ queryKey: ['admin', 'cms', 'import-guide'], queryFn: fetchGuide, enabled: showGuide })
  const tpl = useMutation({ mutationFn: (format: 'xlsx' | 'docx') => downloadTemplate(tplType, format) })
  const exp = useMutation({ mutationFn: () => exportBank(bankId) })
  const preview = useMutation({
    mutationFn: (input: ImportInput) => previewWithMedia(bankId, input, input.kind === 'EXCEL' ? media : [], setStatus),
    onSuccess: (p, input) => onPreview(p, input),
    onSettled: () => setStatus(''),
  })

  const switchTo = (m: 'PASTE' | 'EXCEL' | 'JSON') => {
    setMode(m)
    setFile(null)
    setFileErr('')
  }
  const pick = (f: File | null) => {
    setFileErr('')
    setFile(null)
    const name = f?.name.toLowerCase() ?? ''
    if (f && mode === 'JSON' && !name.endsWith('.json')) return setFileErr('Chỉ nhận file .json.')
    if (f && mode === 'EXCEL' && !name.endsWith('.xlsx') && !name.endsWith('.docx')) return setFileErr('Chỉ nhận file .xlsx hoặc .docx.')
    if (f && f.size > MAX_FILE_BYTES) return setFileErr('File quá lớn (tối đa 2 MB).')
    setFile(f)
  }
  const pickMedia = (files: FileList | null) => files?.length && onMedia(mediaOnly(toPicked(files)))
  const pickFolder = (files: FileList | null) => {
    if (!files?.length) return
    const all = toPicked(files)
    onMedia(mediaOnly(all))
    const books = officeIn(all)
    if (books.length === 1) pick(books[0].file)
    else if (books.length || !file) {
      setFile(null)
      setFileErr(books.length ? 'Thư mục có nhiều file Excel, Word. Hãy chọn riêng.' : 'Thư mục không có file Excel, Word. Hãy chọn riêng.')
    }
  }
  const input: ImportInput | null = mode === 'PASTE' ? (text.trim() ? { kind: 'PASTE', text } : null) : file ? { kind: mode, file } : null

  return (
    <>
      <nav aria-label="Cách nhập" className="flex flex-wrap gap-2">
        <button type="button" aria-pressed={mode === 'PASTE'} onClick={() => switchTo('PASTE')} className={tab(mode === 'PASTE')}>
          Dán nhanh
        </button>
        <button type="button" aria-pressed={mode === 'EXCEL'} onClick={() => switchTo('EXCEL')} className={tab(mode === 'EXCEL')}>
          Excel / Word
        </button>
        <button type="button" aria-pressed={mode === 'JSON'} onClick={() => switchTo('JSON')} className={tab(mode === 'JSON')}>
          JSON
        </button>
      </nav>

      {mode === 'PASTE' ? (
        <Block title="Dán nội dung câu hỏi">
          <p className="text-[13px] text-ink-secondary">
            Hỗ trợ {pasteTypes().length} dạng: {pasteTypes().map((t) => t.label).join(', ')}. Mỗi dạng mở bằng dòng "# Tên dạng", mỗi câu bắt đầu bằng "Q:".
          </p>
          <label htmlFor="paste" className={labelCls}>
            Nội dung
          </label>
          <textarea id="paste" value={text} onChange={(e) => onText(e.target.value)} rows={14} className={`${inputCls} py-3 font-mono text-sm`} />
          <div className="flex flex-wrap gap-2">
            <button type="button" className={btnOutline} onClick={() => onText(PASTE_SAMPLE)}>
              Chèn ví dụ
            </button>
            <button type="button" className={btnOutline} onClick={() => setShowGuide((v) => !v)}>
              {showGuide ? 'Ẩn hướng dẫn' : 'Xem hướng dẫn'}
            </button>
          </div>
          {showGuide && (
            <div className="rounded-[8px] border border-line bg-muted p-3">
              {guide.isPending && <p role="status">Đang tải...</p>}
              {guide.isError && <p role="alert">Không tải được hướng dẫn.</p>}
              {guide.data && <pre className="whitespace-pre-wrap break-words text-sm font-semibold text-ink">{guide.data}</pre>}
            </div>
          )}
        </Block>
      ) : mode === 'JSON' ? (
        <Block title="Tải file JSON">
          <p className="text-[13px] text-ink-secondary">File .json theo gói pps-bank/1, tối đa 2 MB; mỗi Phần, Nhóm, Câu có khóa (key).</p>
          <label htmlFor="json" className={labelCls}>
            Chọn file
          </label>
          <input id="json" type="file" accept=".json,application/json" onChange={(e) => pick(e.target.files?.[0] ?? null)} className="font-semibold" />
          {fileErr && (
            <p role="alert" className="text-sm font-bold text-danger-fg">
              {fileErr}
            </p>
          )}
        </Block>
      ) : (
        <Block title="Tải file Excel hoặc Word">
          <p className="text-[13px] text-ink-secondary">
            File .xlsx hoặc .docx, tối đa 2 MB. Soạn theo mẫu và giữ nguyên tên cột.
          </p>
          <div className="flex flex-wrap items-end gap-2">
            <div className="flex flex-col gap-2">
              <label htmlFor="tpl" className={labelCls}>
                Dạng của file mẫu
              </label>
              <DropdownSelect id="tpl" value={tplType} onChange={(e) => setTplType(e.target.value)} className={inputCls}>
                {TEMPLATE_TYPES.map((t) => (
                  <option key={t.type} value={t.type}>
                    {t.label}
                  </option>
                ))}
              </DropdownSelect>
            </div>
            <button type="button" className={btnOutline} disabled={tpl.isPending} onClick={() => tpl.mutate('xlsx')}>
              Tải mẫu Excel
            </button>
            <button type="button" className={btnOutline} disabled={tpl.isPending} onClick={() => tpl.mutate('docx')}>
              Tải mẫu Word
            </button>
            <button type="button" className={btnOutline} disabled={exp.isPending} onClick={() => exp.mutate()}>
              {exp.isPending ? 'Đang xuất...' : 'Xuất bộ ra Excel'}
            </button>
          </div>
          <p className="text-[13px] text-ink-secondary">Xuất bộ để sửa rồi nhập lại: câu chưa có khóa được gán mã Q và số câu.</p>
          {tpl.isError && <WriteError error={tpl.error} />}
          {exp.isError && <WriteError error={exp.error} />}
          <div className="flex flex-wrap items-center gap-2">
            <button type="button" className={btnOutline} onClick={() => fileRef.current?.click()}>
              Chọn file .xlsx hoặc .docx
            </button>
            <input ref={fileRef} type="file" hidden aria-label="Chọn file .xlsx hoặc .docx" accept=".xlsx,.docx" onChange={(e) => pick(e.target.files?.[0] ?? null)} />
            <span className="font-semibold text-ink-secondary">{file ? file.name : 'Chưa chọn file'}</span>
          </div>
          <p className="text-[13px] text-ink-secondary">
            Có media: ghi tên file ở cột media (vd audio/part1.mp3), rồi chọn các file hoặc cả thư mục.
          </p>
          <div className="flex flex-wrap items-center gap-2">
            <button type="button" className={btnOutline} onClick={() => mediaRef.current?.click()}>
              Chọn media
            </button>
            <button type="button" className={btnOutline} onClick={() => folderRef.current?.click()}>
              Chọn thư mục
            </button>
            <input ref={mediaRef} type="file" hidden multiple aria-label="Chọn media" accept={MEDIA_ACCEPT} onChange={(e) => { pickMedia(e.target.files); e.target.value = '' }} />
            <input ref={folderRef} type="file" hidden multiple aria-label="Chọn thư mục" {...{ webkitdirectory: '' }} onChange={(e) => { pickFolder(e.target.files); e.target.value = '' }} />
            <span className="font-semibold text-ink-secondary">{media.length ? `${media.length} file media` : 'Chưa chọn media'}</span>
          </div>
          {fileErr && (
            <p role="alert" className="text-sm font-bold text-danger-fg">
              {fileErr}
            </p>
          )}
        </Block>
      )}

      {preview.isError && <WriteError error={preview.error} />}
      <div>
        <button type="button" className={btnPrimary} disabled={!input || preview.isPending} onClick={() => input && preview.mutate(input)}>
          {preview.isPending ? status || 'Đang kiểm tra...' : 'Kiểm tra dữ liệu'}
        </button>
      </div>
    </>
  )
}
