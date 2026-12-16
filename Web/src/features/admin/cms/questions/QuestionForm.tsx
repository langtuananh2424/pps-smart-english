import { useRef, useState } from 'react'
import { Button, Textarea } from '../../../../components/staff'
import { ApiError } from '../../../../lib/api'
import { WriteError } from '../../ui'
import { Block } from '../staffForm'
import { send, useCmsWrite } from './api'
import { useDirtyReport } from './dirty'
import { emptyDraft, fromDetail, toRequest } from './draft'
import { Err, Labeled, smBtn, smInput } from './fields'
import { REGISTRY } from './forms/registry'
import { MediaPanel } from './MediaPanel'
import { Preview } from './Preview'
import { RichText } from './RichText'
import { TagSection } from './TagSection'
import { FAMILIES, TYPES, cmsLabelOf } from '../../../exercises/questionTypes'
import { SKILLS, takesSkill, type BankView, type Draft, type GrammarElement, type GroupView, type QuestionDetail, type QuestionType, type TopicTag } from './types'
import { uploadImage } from './upload'
import { detailsOf, errAt } from './util'

interface Props {
  bank: BankView
  question: QuestionDetail | null
  groups: GroupView[]
  elements: GrammarElement[]
  nextSortOrder: number
  defaultGroupId?: number | null // câu mới mở từ nút "Thêm câu vào nhóm"
  onCancel: () => void
  onSaved: (id: number) => void
  onDeleted: () => void
}

const KNOWN = ['type', 'variant', 'topicTags', 'prompt', 'promptHtml', 'instruction', 'explanation', 'skill', 'groupId', 'choices', 'payload', 'answerKey', 'media', 'grammarElementCodes', 'transcriptExcerpt']

// Cột giữa (biểu mẫu) và cột phải (xem trước) của màn soạn; là fragment để nằm thẳng trong lưới ba cột.
export function QuestionForm({ bank, question, groups, elements, nextSortOrder, defaultGroupId = null, onCancel, onSaved, onDeleted }: Props) {
  const [draft, setDraft] = useState<Draft>(() => (question ? fromDetail(question) : { ...emptyDraft(), groupId: defaultGroupId }))
  const baseline = useRef(JSON.stringify(draft))
  const savedId = useRef<number | null>(question?.id ?? null)
  const markClean = useDirtyReport('q', draft)
  const patch = (p: Partial<Draft>) => setDraft((d) => ({ ...d, ...p }))
  const { Editor } = REGISTRY[draft.type]
  const group = groups.find((g) => g.id === draft.groupId)
  const layout = group?.layout ?? null
  // Script riêng của câu chỉ có nghĩa khi nhóm có audio hoặc video.
  const hasMedia = !!(group && (group.audioAssetId != null || group.videoAssetId != null || group.videoYoutubeId))

  const save = useCmsWrite(async () => {
    const bad = draft.media.find((m) => !m.altText.trim())
    if (bad) throw new ApiError(400, 'validation_failed', 'Dữ liệu không hợp lệ', { media: 'Cần mô tả (alt) cho mọi ảnh' })
    const body = toRequest(draft, bank)
    // Đã lưu câu mà bước ảnh lỗi thì lần thử lại sửa câu đó, không tạo câu trùng.
    const id = savedId.current
    const q = id
      ? await send<QuestionDetail>('PATCH', `/questions/${id}`, body)
      : await send<QuestionDetail>('POST', `/banks/${bank.id}/questions`, { ...body, sortOrder: nextSortOrder })
    savedId.current = q.id
    if (draft.media.length || question?.media.length) {
      await send('PUT', `/questions/${q.id}/media`, { items: draft.media.map(({ assetId, role, displaySize, altText }) => ({ assetId, role, displaySize, altText })) })
    }
    return q
  })
  const remove = useCmsWrite(() => send<void>('DELETE', `/questions/${question!.id}`))

  const errors = detailsOf(save.error)
  const changeType = (t: QuestionType) => {
    if (t === draft.type) return
    if (!window.confirm('Đổi dạng câu sẽ xóa dữ liệu riêng của dạng cũ (giữ lại đề bài). Tiếp tục?')) return
    patch({ type: t, ...REGISTRY[t].empty() })
  }
  const toggleCode = (code: string) =>
    patch({ grammarCodes: draft.grammarCodes.includes(code) ? draft.grammarCodes.filter((c) => c !== code) : [...draft.grammarCodes, code] })
  const toggleTopicTag = (tag: TopicTag) =>
    patch({ topicTags: draft.topicTags.includes(tag) ? draft.topicTags.filter((t) => t !== tag) : [...draft.topicTags, tag] })
  const placement = bank.purpose === 'PLACEMENT'
  const leftover = Object.entries(errors).filter(([k]) => !KNOWN.some((p) => k === p || k.startsWith(`${p}.`) || k.startsWith(`${p}[`)))

  return (
    <>
      <form
        className="flex min-w-0 flex-col gap-4"
        aria-label="Biểu mẫu câu hỏi"
        onSubmit={async (e) => {
          e.preventDefault()
          const q = await save.mutateAsync().catch(() => null)
          if (q) {
            markClean()
            baseline.current = JSON.stringify(draft)
            onSaved(q.id)
          }
        }}
      >
        {question?.regradeRequired && (
          <p role="status" className="rounded-[8px] bg-reward-bg p-3 text-[13px] font-bold text-reward-fg">
            Đã có học viên làm câu này. Đổi đáp án cần chấm lại.
          </p>
        )}
        <Block
          title={question ? 'Sửa câu hỏi' : 'Câu hỏi mới'}
          action={
            <Button type="submit" variant="primary" disabled={save.isPending}>
              Lưu câu hỏi
            </Button>
          }
        >
          <Labeled label="Dạng câu" htmlFor="q-type">
            <select id="q-type" value={draft.type} onChange={(e) => changeType(e.target.value as QuestionType)} className={smInput}>
              {FAMILIES
                // D-161: nhóm IELTS chỉ ở bộ của khóa IELTS.
                .filter((f) => f.code !== 'IELTS' || bank.ielts)
                .map((f) => ({ f, types: TYPES.filter((t) => t.family === f.code) }))
                .filter(({ types }) => types.length > 0)
                .map(({ f, types }) => (
                  <optgroup key={f.code} label={f.label}>
                    {types.map((t) => (
                      <option key={t.code} value={t.code}>
                        {cmsLabelOf(t.code)}
                      </option>
                    ))}
                  </optgroup>
                ))}
            </select>
            <Err list={errAt(errors, 'type')} />
          </Labeled>
          <Labeled label="Hướng dẫn (hiện phía trên câu)" htmlFor="q-instruction">
            <input id="q-instruction" maxLength={300} value={draft.instruction} onChange={(e) => patch({ instruction: e.target.value })} className={smInput} />
            <Err list={errAt(errors, 'instruction')} />
          </Labeled>
          <RichText
            label="Đề bài"
            value={draft.promptHtml}
            onChange={(promptHtml) => patch({ promptHtml })}
            upload={uploadImage}
            onImage={(img) => setDraft((d) => ({ ...d, media: [...d.media, { assetId: img.id, url: img.url, role: 'INLINE', displaySize: 'MD', altText: '' }] }))}
          />
          <Err list={errAt(errors, 'prompt', 'promptHtml')} />
          <MediaPanel media={draft.media} onChange={(media) => patch({ media })} allowDiagram={draft.type === 'GAP_FILL' && typeof draft.payload.slot !== 'string'} errors={errAt(errors, 'media')} />
          {groups.length > 0 && (
            <Labeled label="Nhóm câu" htmlFor="q-group">
              <select id="q-group" value={draft.groupId ?? ''} onChange={(e) => patch({ groupId: e.target.value ? Number(e.target.value) : null })} className={smInput}>
                <option value="">Không thuộc nhóm</option>
                {groups.map((g, i) => (
                  <option key={g.id} value={g.id}>
                    {g.title || `Nhóm ${i + 1}`}
                  </option>
                ))}
              </select>
              <Err list={errAt(errors, 'groupId')} />
            </Labeled>
          )}
          {(placement || bank.mode === 'EXAM') && takesSkill(draft.type) && (
            <Labeled label="Kỹ năng" htmlFor="q-skill">
              <select id="q-skill" value={draft.skill} onChange={(e) => patch({ skill: e.target.value })} className={smInput}>
                <option value="">Chọn kỹ năng</option>
                {SKILLS.map((s) => (
                  <option key={s}>{s}</option>
                ))}
              </select>
              <Err list={errAt(errors, 'skill')} />
            </Labeled>
          )}
        </Block>

        <Block title="Đáp án">
          <Editor draft={draft} patch={patch} errors={errors} elements={elements} layout={layout} ielts={bank.ielts} />
          <Err list={errAt(errors, 'payload', 'answerKey', 'variant')} />
        </Block>

        <Block title="Giải thích và thẻ">
          <Labeled label="Giải thích (hiện sau khi chấm)" htmlFor="q-explanation">
            <Textarea id="q-explanation" rows={3} maxLength={5000} value={draft.explanation} onChange={(e) => patch({ explanation: e.target.value })} />
            <Err list={errAt(errors, 'explanation')} />
          </Labeled>
          {hasMedia && (
            <Labeled label="Script riêng của câu (để trống = dùng script của nhóm)" htmlFor="q-transcript">
              <Textarea id="q-transcript" rows={2} maxLength={5000} value={draft.transcriptExcerpt} onChange={(e) => patch({ transcriptExcerpt: e.target.value })} />
              <Err list={errAt(errors, 'transcriptExcerpt')} />
            </Labeled>
          )}
          <TagSection
            topicTags={draft.topicTags}
            grammarCodes={draft.grammarCodes}
            elements={elements}
            onTopic={toggleTopicTag}
            onGrammar={toggleCode}
            topicErrors={errAt(errors, 'topicTags')}
            grammarErrors={errAt(errors, 'grammarElementCodes')}
          />
        </Block>

        {leftover.length > 0 && <Err list={leftover.map(([, v]) => v)} />}
        {remove.isError && <WriteError error={remove.error} hideDetails />}
        {question && (
          <div className="flex flex-wrap gap-2">
            <button
              type="button"
              className={smBtn}
              onClick={async () => {
                if (!window.confirm('Xóa câu hỏi này?')) return
                if (await remove.mutateAsync().then(() => true, () => false)) onDeleted()
              }}
            >
              Xóa câu
            </button>
          </div>
        )}
        {/* Thanh lưu dính đáy để không phải cuộn lên đầu form */}
        <div className="sticky bottom-0 z-10 flex flex-wrap items-center gap-2 rounded-[8px] border border-line bg-surface p-2 shadow-sm" role="group" aria-label="Thao tác câu hỏi">
          <div className="min-w-0 flex-1">
            {save.isError && <WriteError error={save.error} hideDetails />}
            {save.isPending && <p role="status" className="font-bold text-ink-secondary">Đang lưu...</p>}
            {save.isSuccess && !save.isPending && <p role="status" className="font-bold text-success-fg">Đã lưu.</p>}
          </div>
          <button
            type="button"
            className={smBtn}
            onClick={() => {
              if (JSON.stringify(draft) !== baseline.current && !window.confirm('Bỏ thay đổi?')) return
              onCancel()
            }}
          >
            Hủy
          </button>
          <Button type="submit" variant="primary" disabled={save.isPending}>
            Lưu câu hỏi
          </Button>
        </div>
      </form>
      <Preview draft={draft} elements={elements} group={group} part={groups.find((g) => g.id === group?.partId)} />
    </>
  )
}
