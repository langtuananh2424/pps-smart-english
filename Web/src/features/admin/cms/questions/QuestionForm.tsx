import { DropdownSelect } from '../../../../components/DropdownSelect'
import { useRef, useState } from 'react'
import { Button, Textarea } from '../../../../components/staff'
import { ApiError } from '../../../../lib/api'
import { WriteError } from '../../ui'
import { Block } from '../staffForm'
import { send, useCmsWrite } from './api'
import { newQuestionSlot } from './ordering'
import { useDirtyReport } from './dirty'
import { emptyDraft, fromDetail, toRequest } from './draft'
import { Err, Labeled, smBtn, smInput } from './fields'
import { REGISTRY } from './forms/registry'
import { MediaPanel } from './MediaPanel'
import { RichText } from './RichText'
import { TagSection } from './TagSection'
import { FAMILIES, TYPES, cmsLabelOf } from '../../../exercises/questionTypes'
import { needsRegrade, SKILLS, takesSkill, type BankView, type Draft, type GrammarElement, type GroupView, type QuestionDetail, type QuestionType, type TopicTag } from './types'
import { uploadImage } from './upload'
import { detailsOf, errAt } from './util'

interface Props {
  bank: BankView
  question: QuestionDetail | null
  groups: GroupView[]
  elements: GrammarElement[]
  questions: QuestionDetail[] // mọi câu của bộ, để xếp câu mới đúng chỗ
  defaultGroupId?: number | null // câu mới mở từ nút "+ Thêm câu" của một bài
  onCancel: () => void
  onSaved: (id: number) => void
  onDeleted: () => void
}

const KNOWN = ['type', 'variant', 'topicTags', 'prompt', 'promptHtml', 'instruction', 'explanation', 'skill', 'groupId', 'choices', 'payload', 'answerKey', 'media', 'grammarElementCodes', 'transcriptExcerpt']

// Biểu mẫu một câu, cột phải của màn soạn. Xem như học viên: nút "Xem" ở danh sách.
export function QuestionForm({ bank, question, groups, elements, questions, defaultGroupId = null, onCancel, onSaved, onDeleted }: Props) {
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
    let q: QuestionDetail
    if (id) q = await send<QuestionDetail>('PATCH', `/questions/${id}`, body)
    else {
      const { sortOrder, shift } = newQuestionSlot(questions, groups, draft.groupId)
      q = await send<QuestionDetail>('POST', `/banks/${bank.id}/questions`, { ...body, sortOrder })
      savedId.current = q.id
      for (const s of shift) await send('PATCH', `/questions/${s.id}`, { sortOrder: s.sortOrder + 1 })
    }
    savedId.current = q.id
    if (draft.media.length || question?.media.length) {
      await send('PUT', `/questions/${q.id}/media`, { items: draft.media.map(({ assetId, role, displaySize, altText }) => ({ assetId, role, displaySize, altText })) })
    }
    return q
  })
  const remove = useCmsWrite(() => send<void>('DELETE', `/questions/${question!.id}`))

  const errors = detailsOf(save.error)
  const practiceBank = bank.purpose !== 'PLACEMENT' && bank.mode !== 'EXAM'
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
          {needsRegrade(question) ? 'Đáp án đã đổi sau khi có học viên làm. Cần chấm lại các bài đã nộp.' : 'Đã có học viên làm câu này. Đổi đáp án cần chấm lại.'}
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
          <DropdownSelect id="q-type" value={draft.type} onChange={(e) => changeType(e.target.value as QuestionType)} className={smInput}>
            {FAMILIES
              // D-161: nhóm IELTS chỉ ở bộ của khóa IELTS.
              .filter((f) => f.code !== 'IELTS' || bank.ielts)
              // D-240: Đọc to từ chấm trên máy học viên nên chỉ có ở bộ luyện tập.
              .map((f) => ({ f, types: TYPES.filter((t) => t.family === f.code && (t.code !== 'PRONOUNCE_WORD' || practiceBank || draft.type === t.code)
                // D-262: đề đầu vào chỉ IELTS có Viết, Nói; không có dạng phản xạ.
                && (draft.type === t.code || !placement
                  || (!['SPEAKING_REFLEX', 'REFLEX_CLIP'].includes(t.code) && (bank.placementKind !== 'CEFR' || !['WRITING', 'SPEAKING'].includes(t.code))))) }))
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
          </DropdownSelect>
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
          <Labeled label="Thuộc bài (Ex.)" htmlFor="q-group">
            <DropdownSelect id="q-group" value={draft.groupId ?? ''} onChange={(e) => patch({ groupId: e.target.value ? Number(e.target.value) : null })} className={smInput}>
              <option value="">Không thuộc bài nào</option>
              {groups.map((g, i) => (
                <option key={g.id} value={g.id}>
                  {g.title || `Bài ${i + 1}`}
                </option>
              ))}
            </DropdownSelect>
            <Err list={errAt(errors, 'groupId')} />
          </Labeled>
        )}
        {(placement || bank.mode === 'EXAM') && takesSkill(draft.type) && (
          <Labeled label="Kỹ năng" htmlFor="q-skill">
            <DropdownSelect id="q-skill" value={draft.skill} onChange={(e) => patch({ skill: e.target.value })} className={smInput}>
              <option value="">Chọn kỹ năng</option>
              {SKILLS.map((s) => (
                <option key={s}>{s}</option>
              ))}
            </DropdownSelect>
            <Err list={errAt(errors, 'skill')} />
          </Labeled>
        )}
      </Block>

      <Block title="Đáp án">
        <Editor draft={draft} patch={patch} errors={errors} elements={elements} layout={layout} ielts={bank.ielts} placement={placement} group={group ?? null} />
        <Err list={errAt(errors, 'payload', 'answerKey', 'variant')} />
      </Block>

      <Block title="Giải thích và thẻ">
        <Labeled label="Giải thích (hiện sau khi chấm)" htmlFor="q-explanation">
          <Textarea id="q-explanation" rows={3} maxLength={5000} value={draft.explanation} onChange={(e) => patch({ explanation: e.target.value })} />
          <Err list={errAt(errors, 'explanation')} />
        </Labeled>
        {hasMedia && (
          <Labeled label="Script riêng của câu (để trống = dùng script của bài)" htmlFor="q-transcript">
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
  )
}
