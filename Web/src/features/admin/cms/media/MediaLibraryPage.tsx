import { useRef, useState } from 'react'
import { ApiError } from '../../../../lib/api'
import { Button, DataTable, FilterBar, PageHeader, SearchInput, Select, staffIcon } from '../../../../components/staff'
import { LoadMoreButton } from '../../staffFields'
import { useDebounced } from '../../useDebounced'
import { Loading, RetryError, WriteError } from '../../ui'
import { uploadAudio, uploadImage, uploadVideo } from '../questions/upload'
import { useMediaLibrary, useMediaWrite, type LibraryItem } from './api'
import { ExternalLinkForm } from './ExternalLinkForm'
import { details, KIND_LABEL, uploadKind } from './format'
import { MediaPreview, Thumb } from './MediaPreview'

const ACCEPT = 'image/jpeg,image/png,image/webp,image/gif,audio/*,video/mp4'

async function uploadOne(file: File, onProgress: (pct: number) => void): Promise<number> {
  const kind = uploadKind(file)
  if (kind === 'IMAGE') return (await uploadImage(file)).id
  if (kind === 'AUDIO') return (await uploadAudio(file)).id
  if (kind === 'VIDEO') return (await uploadVideo(file, onProgress)).id
  throw new ApiError(400, 'upload_unsupported', `Không hỗ trợ tệp ${file.name}: chỉ nhận ảnh, audio hoặc video mp4.`)
}

// bulk-import-spec mục 5: tải media lên một lần, chép mã M{id} để điền vào file nhập (cột Media, Audio, Video).
export function MediaLibraryPage() {
  const [kind, setKind] = useState('')
  const [q, setQ] = useState('')
  const [linkForm, setLinkForm] = useState(false)
  const [preview, setPreview] = useState<LibraryItem | null>(null)
  const [notice, setNotice] = useState('')
  const [pct, setPct] = useState<number | null>(null)
  const input = useRef<HTMLInputElement>(null)
  const list = useMediaLibrary({ kind, q: useDebounced(q.trim()) })
  const rows = list.data?.pages.flatMap((p) => p.data) ?? []

  const upload = useMediaWrite(async (files: File[]) => {
    const ids: number[] = []
    for (const f of files) {
      setPct(null)
      ids.push(await uploadOne(f, setPct))
    }
    return ids
  })
  const pickFiles = (files: FileList | null) => {
    if (!files?.length) return
    setNotice('')
    upload.mutate(Array.from(files), {
      onSuccess: (ids) => setNotice(`Đã tải lên ${ids.map((id) => `M${id}`).join(', ')}.`),
      onSettled: () => setPct(null),
    })
    if (input.current) input.current.value = ''
  }

  const copy = async (m: LibraryItem) => {
    try {
      await navigator.clipboard.writeText(m.code)
      setNotice(`Đã chép mã ${m.code}.`)
    } catch {
      setNotice(`Không chép được, mã là ${m.code}.`)
    }
  }

  return (
    <div className="flex flex-col gap-4">
      <PageHeader
        title="Thư viện media"
        subtitle="Tải ảnh, audio, video hoặc dán link, rồi chép mã M{số} vào file nhập câu hỏi."
        actions={
          <>
            <Button variant="secondary" onClick={() => setLinkForm(true)}>
              Thêm từ link
            </Button>
            <Button variant="primary" icon={staffIcon.upload} disabled={upload.isPending} onClick={() => input.current?.click()}>
              {upload.isPending ? (pct !== null ? `Đang tải ${pct}%` : 'Đang tải lên...') : 'Tải lên'}
            </Button>
          </>
        }
      />
      <input ref={input} type="file" multiple accept={ACCEPT} className="hidden" aria-label="Chọn tệp media" onChange={(e) => pickFiles(e.target.files)} />
      {upload.isError && <WriteError error={upload.error} />}
      {notice && (
        <p role="status" className="font-bold text-success">
          {notice}
        </p>
      )}
      {linkForm && (
        <ExternalLinkForm
          onCancel={() => setLinkForm(false)}
          onAdded={(m) => {
            setLinkForm(false)
            setNotice(`Đã thêm ${m.code}.`)
          }}
        />
      )}
      {preview && <MediaPreview m={preview} onClose={() => setPreview(null)} />}
      <FilterBar>
        <SearchInput aria-label="Tìm media" placeholder="Tên tệp hoặc mã M{số}" value={q} onChange={(e) => setQ(e.target.value)} className="w-full md:w-[280px]" />
        <Select aria-label="Loại media" value={kind} onChange={(e) => setKind(e.target.value)} className="w-full md:w-44">
          <option value="">Mọi loại</option>
          {Object.entries(KIND_LABEL).map(([k, label]) => (
            <option key={k} value={k}>
              {label}
            </option>
          ))}
        </Select>
      </FilterBar>
      {list.isPending ? (
        <Loading />
      ) : list.isError ? (
        <RetryError error={list.error} onRetry={() => list.refetch()} />
      ) : (
        <DataTable
          caption="Thư viện media"
          rows={rows}
          rowKey={(m) => m.id}
          twoLine
          selectedKey={preview?.id ?? null}
          empty={<p className="font-semibold text-ink-secondary">Chưa có media phù hợp.</p>}
          columns={[
            {
              key: 'thumb',
              header: 'Xem trước',
              width: 'w-24',
              render: (m) => (
                <button type="button" onClick={() => setPreview(m)} aria-label={`Xem trước ${m.code}`} className="rounded focus-visible:outline focus-visible:outline-2">
                  <Thumb m={m} />
                </button>
              ),
            },
            {
              key: 'name',
              header: 'Tên và mã',
              render: (m) => (
                <span className="min-w-0 break-words">
                  {m.originalName ?? 'Chưa có tên'}
                  <span className="block text-xs font-bold text-ink-secondary">{m.code}</span>
                </span>
              ),
            },
            { key: 'kind', header: 'Loại', width: 'w-24', render: (m) => KIND_LABEL[m.kind] },
            { key: 'info', header: 'Thông tin', width: 'w-44', render: (m) => details(m) },
            {
              key: 'copy',
              header: 'Mã',
              width: 'w-28',
              render: (m) => (
                <Button variant="ghost" onClick={() => copy(m)} aria-label={`Chép mã ${m.code}`}>
                  Chép mã
                </Button>
              ),
            },
          ]}
        />
      )}
      {list.hasNextPage && <LoadMoreButton onClick={() => list.fetchNextPage()} busy={list.isFetchingNextPage} />}
    </div>
  )
}
