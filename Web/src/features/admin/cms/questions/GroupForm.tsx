import { useState } from 'react'
import { WriteError } from '../../ui'
import { btnPrimary, Block } from '../staffForm'
import { send, useCmsWrite } from './api'
import { useDirtyReport } from './dirty'
import { Err, Labeled, smBtn, smInput } from './fields'
import { toLayoutBody } from './layout/layoutModel'
import { LayoutSection } from './layout/LayoutSection'
import { RichText } from './RichText'
import type { GroupView, Obj } from './types'
import { uploadAudio, uploadVideo } from './upload'
import { detailsOf, errAt } from './util'

interface Props {
  bankId: number
  group: GroupView | null
  nextSortOrder: number
  groups?: GroupView[] // mọi nhóm của bộ, để chọn Phần
  ielts?: boolean // D-182: chỉ khung IELTS có lớp Phần
  listening?: boolean
  defaultPartId?: number | null
  onSaved: (id: number) => void
  onDeleted: () => void
}

// Nhóm câu: bài đọc dùng chung, audio của part và script (script chỉ dùng cho Nghe ép).
export function GroupForm({ bankId, group, nextSortOrder, groups = [], ielts = false, listening = false, defaultPartId = null, onSaved, onDeleted }: Props) {
  const [partId, setPartId] = useState<number | null>(group?.partId ?? defaultPartId)
  const [playLimit, setPlayLimit] = useState(group?.playLimit != null ? String(group.playLimit) : '')
  const hasChildren = !!group && groups.some((g) => g.partId === group.id)
  const parts = groups.filter((g) => g.partId == null && g.id !== group?.id)
  const inPart = ielts && partId !== null
  const [title, setTitle] = useState(group?.title ?? '')
  const [instruction, setInstruction] = useState(group?.instruction ?? '')
  const [passage, setPassage] = useState(group?.passageHtml ?? '')
  const [transcript, setTranscript] = useState(group?.transcriptHtml ?? '')
  const [audioId, setAudioId] = useState<number | null>(group?.audioAssetId ?? null)
  const [audioErr, setAudioErr] = useState('')
  const [uploading, setUploading] = useState(false)
  // D-156: video là file mp4 đã tải lên hoặc link YouTube, tối đa một trong hai.
  const [videoId, setVideoId] = useState<number | null>(group?.videoAssetId ?? null)
  const [youtube, setYoutube] = useState(group?.videoYoutubeId ?? '')
  // D-159: video YouTube cần thời lượng (giây) nếu nhóm có câu Video từ kết nối; video file đọc thời lượng từ mp4 lúc tải lên.
  const [duration, setDuration] = useState(group?.videoDurationSec != null ? String(group.videoDurationSec) : '')
  const [videoPct, setVideoPct] = useState<number | null>(null)
  const [videoErr, setVideoErr] = useState('')
  // D-154: null = không có bố cục; gửi null khi sửa nghĩa là gỡ.
  const [layout, setLayout] = useState<Obj | null>(group?.layout ?? null)

  const markClean = useDirtyReport('g', { partId, playLimit, title, instruction, passage, transcript, audioId, videoId, youtube, duration, layout })

  const save = useCmsWrite(() => {
    // Sửa: chuỗi rỗng = xóa trường; audioAssetId null = gỡ audio. Tạo: bỏ trường rỗng.
    // Nhóm con không mang nội dung riêng: gửi rỗng để gỡ phần còn sót.
    const own = inPart
      ? { passageHtml: '', transcriptHtml: '', audioAssetId: null, videoAssetId: null, videoYoutube: '', videoDurationSec: null }
      : { passageHtml: passage, transcriptHtml: transcript, audioAssetId: audioId, videoAssetId: videoId, videoYoutube: youtube.trim(), videoDurationSec: youtube.trim() && duration ? Number(duration) : null }
    const body = { title, instruction, ...own, layout: toLayoutBody(layout), ...(ielts ? { partId, playLimit: !inPart && listening && playLimit ? Number(playLimit) : null } : {}) }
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
      aria-label="Biểu mẫu nhóm câu"
      className="flex min-w-0 flex-col gap-4 lg:col-span-2"
      onSubmit={async (e) => {
        e.preventDefault()
        const g = await save.mutateAsync().catch(() => null)
        if (g) {
          markClean()
          onSaved(g.id)
        }
      }}
    >
      <Block title={group ? 'Sửa nhóm câu' : 'Nhóm câu mới'}>
        <Labeled label="Tiêu đề (ví dụ Part 1)" htmlFor="g-title">
          <input id="g-title" maxLength={200} value={title} onChange={(e) => setTitle(e.target.value)} className={smInput} />
          <Err list={errAt(errors, 'title')} />
        </Labeled>
        <Labeled label="Hướng dẫn chung" htmlFor="g-instruction">
          <input id="g-instruction" maxLength={300} value={instruction} onChange={(e) => setInstruction(e.target.value)} className={smInput} />
          <Err list={errAt(errors, 'instruction')} />
        </Labeled>
        {ielts && !hasChildren && (
          <Labeled label="Thuộc Phần" htmlFor="g-part">
            <select id="g-part" className={smInput} value={partId ?? ''} onChange={(e) => setPartId(e.target.value ? Number(e.target.value) : null)}>
              <option value="">Không (là Phần hoặc nhóm độc lập)</option>
              {parts.map((p, i) => (
                <option key={p.id} value={p.id}>
                  {p.title || `Nhóm ${i + 1}`}
                </option>
              ))}
            </select>
            <Err list={errAt(errors, 'partId')} />
          </Labeled>
        )}
        {ielts && listening && !inPart && (
          <Labeled label="Số lần nghe (để trống = theo bộ)" htmlFor="g-play">
            <input id="g-play" type="number" min={1} value={playLimit} onChange={(e) => setPlayLimit(e.target.value)} className={smInput} />
            <Err list={errAt(errors, 'playLimit')} />
          </Labeled>
        )}
        {!inPart && (<>
        <RichText label="Bài đọc" value={passage} onChange={setPassage} />
        <Err list={errAt(errors, 'passageHtml')} />
        <div className="flex flex-col gap-1.5">
          <span className="text-sm font-extrabold text-ink">Audio của part</span>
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
        </div>
        <div className="flex flex-col gap-1.5">
          <span className="text-sm font-extrabold text-ink">Video của nhóm</span>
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
              placeholder="Thời lượng video (giây), bắt buộc với Video từ kết nối"
              type="number"
              min={1}
              value={duration}
              onChange={(e) => setDuration(e.target.value)}
              className={smInput}
            />
          )}
          <Err list={[...(videoErr ? [videoErr] : []), ...errAt(errors, 'videoAssetId'), ...errAt(errors, 'videoYoutube'), ...errAt(errors, 'videoDurationSec')]} />
        </div>
        <RichText label="Script của part (chỉ dùng cho Nghe ép)" value={transcript} onChange={setTranscript} />
        <Err list={errAt(errors, 'transcriptHtml')} />
        </>)}
        <LayoutSection value={layout} onChange={setLayout} errors={errors} />
      </Block>
      {save.isError && <WriteError error={save.error} hideDetails />}
      {remove.isError && <WriteError error={remove.error} hideDetails />}
      {save.isSuccess && !save.isPending && <p role="status" className="font-bold text-success-fg">Đã lưu.</p>}
      <div className="flex flex-wrap gap-2">
        <button type="submit" className={btnPrimary} disabled={save.isPending || uploading || videoPct !== null}>
          Lưu nhóm
        </button>
        {group && (
          <button
            type="button"
            className={smBtn}
            onClick={async () => {
              if (!window.confirm('Xóa nhóm này?')) return
              if (await remove.mutateAsync().then(() => true, () => false)) onDeleted()
            }}
          >
            Xóa nhóm
          </button>
        )}
      </div>
    </form>
  )
}
