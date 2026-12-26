import { DropdownSelect } from '../../../../components/DropdownSelect'
import { useState } from 'react'
import { WriteError } from '../../ui'
import { btnPrimary, Block } from '../staffForm'
import { send, useCmsWrite } from './api'
import { useDirtyReport } from './dirty'
import { Err, Labeled, smBtn, smInput } from './fields'
import { toLayoutBody } from './layout/layoutModel'
import { LayoutSection } from './layout/LayoutSection'
import { RichText } from './RichText'
import { SHARED_LABEL, SharedPicker, type SharedKind } from './SharedPicker'
import type { GroupView, Obj } from './types'
import { uploadAudio, uploadVideo } from './upload'
import { detailsOf, errAt, isEmptyHtml } from './util'

interface Props {
  bankId: number
  group: GroupView | null
  nextSortOrder: number
  groups?: GroupView[] // mọi nhóm của bộ, để chọn bài chứa
  ielts?: boolean // số lần nghe riêng chỉ có ở khung IELTS
  listening?: boolean
  defaultPartId?: number | null
  defaultTitle?: string // điền sẵn khi bấm "Thêm phần A"
  onSaved: (id: number) => void
  onDeleted: () => void
}

// Nhóm câu: bài đọc dùng chung, audio của part và script (script chỉ dùng cho Luyện ép).
export function GroupForm({ bankId, group, nextSortOrder, groups = [], ielts = false, listening = false, defaultPartId = null, defaultTitle = '', onSaved, onDeleted }: Props) {
  const [partId, setPartId] = useState<number | null>(group?.partId ?? defaultPartId)
  const [playLimit, setPlayLimit] = useState(group?.playLimit != null ? String(group.playLimit) : '')
  const hasChildren = !!group && groups.some((g) => g.partId === group.id)
  const parts = groups.filter((g) => g.partId == null && g.id !== group?.id)
  const inPart = partId !== null
  const noun = inPart ? 'phần' : 'bài' // D-219: người soạn chỉ thấy "bài (Ex.)" và "phần" (A, B) nằm trong bài
  const partName = parts.find((p) => p.id === partId)?.title || 'bài'
  const [title, setTitle] = useState(group?.title ?? defaultTitle)
  const [instruction, setInstruction] = useState(group?.instruction ?? '')
  const [passage, setPassage] = useState(group?.passageHtml ?? '')
  const [transcript, setTranscript] = useState(group?.transcriptHtml ?? '')
  const [audioId, setAudioId] = useState<number | null>(group?.audioAssetId ?? null)
  const [audioErr, setAudioErr] = useState('')
  const [uploading, setUploading] = useState(false)
  // D-156: video là file mp4 đã tải lên hoặc link YouTube, tối đa một trong hai.
  const [videoId, setVideoId] = useState<number | null>(group?.videoAssetId ?? null)
  const [youtube, setYoutube] = useState(group?.videoYoutubeId ?? '')
  // D-159: nhóm video có câu trắc nghiệm cần thời lượng; video file đọc thời lượng từ mp4 lúc tải lên.
  const [duration, setDuration] = useState(group?.videoDurationSec != null ? String(group.videoDurationSec) : '')
  const [videoPct, setVideoPct] = useState<number | null>(null)
  const [videoErr, setVideoErr] = useState('')
  // D-154: null = không có bố cục; gửi null khi sửa nghĩa là gỡ.
  const [layout, setLayout] = useState<Obj | null>(group?.layout ?? null)

  // Mục đã có nội dung thì tích sẵn. Bỏ tích là gỡ nội dung của mục đó.
  const filled: Record<SharedKind, boolean> = {
    passage: !isEmptyHtml(passage),
    audio: audioId !== null,
    video: videoId !== null || !!youtube.trim(),
    layout: layout !== null,
  }
  const [shown, setShown] = useState<ReadonlySet<SharedKind>>(() => new Set((Object.keys(filled) as SharedKind[]).filter((k) => filled[k])))
  const clear: Record<SharedKind, () => void> = {
    passage: () => setPassage(''),
    audio: () => { setAudioId(null); setAudioErr('') },
    video: () => { setVideoId(null); setYoutube(''); setDuration(''); setVideoErr('') },
    layout: () => setLayout(null),
  }
  const toggleShared = (k: SharedKind) => {
    const next = new Set(shown)
    if (!next.delete(k)) next.add(k)
    else {
      // Script chỉ có nghĩa khi còn audio hoặc video.
      const dropScript = (k === 'audio' || k === 'video') && !next.has('audio') && !next.has('video')
      const scriptFilled = dropScript && !isEmptyHtml(transcript)
      if ((filled[k] || scriptFilled) && !window.confirm(`Bỏ "${SHARED_LABEL[k]}"${scriptFilled ? ' và script' : ''} đã nhập?`)) return
      clear[k]()
      if (dropScript) setTranscript('')
    }
    setShown(next)
  }
  const busyKinds = new Set<SharedKind>([...(uploading ? ['audio' as const] : []), ...(videoPct !== null ? ['video' as const] : [])])
  const hasScript = shown.has('audio') || shown.has('video') || !isEmptyHtml(transcript)

  const markClean = useDirtyReport('g', { partId, playLimit, title, instruction, passage, transcript, audioId, videoId, youtube, duration, layout })

  const save = useCmsWrite(() => {
    // Sửa: chuỗi rỗng = xóa trường; audioAssetId null = gỡ audio. Tạo: bỏ trường rỗng.
    // Nhóm con không mang nội dung riêng: gửi rỗng để gỡ phần còn sót.
    const own = inPart
      ? { passageHtml: '', transcriptHtml: '', audioAssetId: null, videoAssetId: null, videoYoutube: '', videoDurationSec: null }
      : { passageHtml: passage, transcriptHtml: transcript, audioAssetId: audioId, videoAssetId: videoId, videoYoutube: youtube.trim(), videoDurationSec: youtube.trim() && duration ? Number(duration) : null }
    const body = { title, instruction, ...own, layout: toLayoutBody(layout), partId, ...(ielts ? { playLimit: !inPart && listening && playLimit ? Number(playLimit) : null } : {}) }
    return group ? send<GroupView>('PATCH', `/groups/${group.id}`, body) : send<GroupView>('POST', `/banks/${bankId}/groups`, { ...body, sortOrder: nextSortOrder })
  })
  const remove = useCmsWrite(() => send<void>('DELETE', `/groups/${group!.id}`))
  const errors = detailsOf(save.error)

  const pickAudio = async (f?: File) => {
    if (!f) return
    setAudioErr('')
    setUploading(true)
    try {
      setAudioId((await uploadAudio(f)).id)
    } catch (e) {
      setAudioErr(e instanceof Error ? e.message : 'Tải audio thất bại.')
    } finally {
      setUploading(false)
    }
  }

  const pickVideo = async (f?: File) => {
    if (!f) return
    setVideoErr('')
    setVideoPct(0)
    try {
      setVideoId((await uploadVideo(f, setVideoPct)).id)
      setYoutube('')
    } catch (e) {
      setVideoErr(e instanceof Error ? e.message : 'Tải video thất bại.')
    } finally {
      setVideoPct(null)
    }
  }

  return (
    <form
      aria-label="Biểu mẫu bài"
      className="flex min-w-0 flex-col gap-4"
      onSubmit={async (e) => {
        e.preventDefault()
        // Phần không có bài đọc, audio, video riêng: lưu là xóa các mục này của bài vừa được chuyển vào.
        const lost = (['passage', 'audio', 'video'] as const).filter((k) => filled[k])
        if (inPart && lost.length && !window.confirm(`Đưa vào ${partName} sẽ xóa ${lost.map((k) => SHARED_LABEL[k]).join(', ')} của bài này. Muốn giữ thì nhập ở ${partName} trước. Vẫn lưu?`)) return
        const g = await save.mutateAsync().catch(() => null)
        if (g) {
          markClean()
          onSaved(g.id)
        }
      }}
    >
      <Block title={inPart ? `${group ? 'Sửa phần' : 'Phần mới'} trong ${partName}` : group ? 'Sửa bài (Ex.)' : 'Bài (Ex.) mới'}>
        <Labeled label={inPart ? 'Tên phần (ví dụ Ex. 3A, Questions 1–7)' : 'Tên bài (ví dụ Ex. 1, Ex. 3A, Part 1)'} htmlFor="g-title">
          <input id="g-title" maxLength={200} value={title} onChange={(e) => setTitle(e.target.value)} className={smInput} />
          <Err list={errAt(errors, 'title')} />
        </Labeled>
        <Labeled label="Hướng dẫn chung" htmlFor="g-instruction">
          <input id="g-instruction" maxLength={300} value={instruction} onChange={(e) => setInstruction(e.target.value)} className={smInput} />
          <Err list={errAt(errors, 'instruction')} />
        </Labeled>
        {/* Tạo mới thì nơi chứa đã rõ từ nút bấm; chỉ cần khi chuyển bài, phần đã có sang chỗ khác. */}
        {group && !hasChildren && parts.length > 0 && (
          <Labeled label="Nằm trong bài" htmlFor="g-part">
            <DropdownSelect id="g-part" className={smInput} value={partId ?? ''} onChange={(e) => setPartId(e.target.value ? Number(e.target.value) : null)}>
              <option value="">Không, đây là một bài riêng</option>
              {parts.map((p, i) => (
                <option key={p.id} value={p.id}>
                  {p.title || `Bài ${i + 1}`}
                </option>
              ))}
            </DropdownSelect>
          </Labeled>
        )}
        <Err list={errAt(errors, 'partId')} />
        {inPart && <p className="text-sm font-semibold text-ink-secondary">Có bài đọc, audio, video chung cho các phần thì nhập ở "Sửa thông tin Ex" của {partName}.</p>}
        {ielts && listening && !inPart && (
          <Labeled label="Số lần nghe (để trống = theo bộ)" htmlFor="g-play">
            <input id="g-play" type="number" min={1} value={playLimit} onChange={(e) => setPlayLimit(e.target.value)} className={smInput} />
            <Err list={errAt(errors, 'playLimit')} />
          </Labeled>
        )}
        <SharedPicker
          legend={inPart ? 'Phần này có (tích vào để nhập)' : 'Dùng chung cho cả bài (tích vào để nhập)'}
          kinds={inPart ? ['layout'] : ['passage', 'audio', 'video', 'layout']}
          value={shown}
          busy={busyKinds}
          onToggle={toggleShared}
        />
        {!inPart && (<>
        {shown.has('passage') && <RichText label="Bài đọc" value={passage} onChange={setPassage} />}
        <Err list={errAt(errors, 'passageHtml')} />
        {shown.has('audio') && <div className="flex flex-col gap-1.5">
          <span className="text-sm font-extrabold text-ink">Audio của bài</span>
          <div className="flex flex-wrap items-center gap-2">
            <label className={`${smBtn} cursor-pointer`}>
              {uploading ? 'Đang tải...' : audioId ? 'Đổi audio' : 'Tải audio lên'}
              <input type="file" hidden accept="audio/*" aria-label="Tệp audio" disabled={uploading} onChange={(e) => { void pickAudio(e.target.files?.[0]); e.target.value = '' }} />
            </label>
            {audioId !== null && (
              <>
                <span className="font-bold text-ink-secondary">Đã gắn audio.</span>
                <button type="button" className={smBtn} onClick={() => setAudioId(null)}>
                  Gỡ audio
                </button>
              </>
            )}
          </div>
          <Err list={[...(audioErr ? [audioErr] : []), ...errAt(errors, 'audioAssetId')]} />
        </div>}
        {shown.has('video') && <div className="flex flex-col gap-1.5">
          <span className="text-sm font-extrabold text-ink">Video của bài</span>
          <div className="flex flex-wrap items-center gap-2">
            <label className={`${smBtn} cursor-pointer`}>
              {videoPct !== null ? `Đang tải ${videoPct}%` : videoId ? 'Đổi video' : 'Tải video MP4 lên'}
              <input type="file" hidden accept="video/mp4" aria-label="Tệp video" disabled={videoPct !== null} onChange={(e) => { void pickVideo(e.target.files?.[0]); e.target.value = '' }} />
            </label>
            {videoId !== null && (
              <>
                <span className="font-bold text-ink-secondary">Đã gắn video.</span>
                <button type="button" className={smBtn} onClick={() => setVideoId(null)}>
                  Gỡ video
                </button>
              </>
            )}
          </div>
          <input
            aria-label="Link YouTube"
            placeholder="Hoặc dán link YouTube"
            value={youtube}
            onChange={(e) => { setYoutube(e.target.value); if (e.target.value.trim()) setVideoId(null) }}
            className={smInput}
          />
          {youtube.trim() && (
            <input
              aria-label="Thời lượng video YouTube (giây)"
              placeholder="Thời lượng (giây)"
              type="number"
              min={1}
              value={duration}
              onChange={(e) => setDuration(e.target.value)}
              className={smInput}
            />
          )}
          <Err list={[...(videoErr ? [videoErr] : []), ...errAt(errors, 'videoAssetId'), ...errAt(errors, 'videoYoutube'), ...errAt(errors, 'videoDurationSec')]} />
        </div>}
        {hasScript && <RichText label="Script của bài (chỉ dùng cho Luyện ép bài Nghe)" value={transcript} onChange={setTranscript} />}
        <Err list={errAt(errors, 'transcriptHtml')} />
        </>)}
        {shown.has('layout') && <LayoutSection value={layout} onChange={setLayout} errors={errors} />}
      </Block>
      {save.isError && <WriteError error={save.error} hideDetails />}
      {remove.isError && <WriteError error={remove.error} hideDetails />}
      {save.isSuccess && !save.isPending && <p role="status" className="font-bold text-success-fg">Đã lưu.</p>}
      <div className="flex flex-wrap gap-2">
        <button type="submit" className={btnPrimary} disabled={save.isPending || uploading || videoPct !== null}>
          Lưu {noun}
        </button>
        {group && (
          <button
            type="button"
            className={smBtn}
            onClick={async () => {
              if (!window.confirm(`Xóa ${noun} này?`)) return
              if (await remove.mutateAsync().then(() => true, () => false)) onDeleted()
            }}
          >
            Xóa {noun}
          </button>
        )}
      </div>
    </form>
  )
}
