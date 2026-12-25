import { useState } from 'react'
import { Icon } from '../../../components/Icon'
import { Button, IconButton, Select, staffIcon } from '../../../components/staff'
import { PRACTICE_SKILLS } from '../../exercises/practiceSets/skills'
import { AdminDialog, confirmDiscard } from '../AdminDialog'
import { WriteError } from '../ui'
import { ApiError } from '../../../lib/api'
import { cmsWrites, useCmsWrite, useCourseTree, type LayoutItem, type Status, type TopicNode } from './api'
import {
  addSection, applyTemplate, fromLayout, isDirty, itemKey, locate, moveItem, removeSection, shiftItem, shiftSection, titleErrors, toBody, updateSection,
  type Draft, type DraftSection, type Template,
} from './layoutDraft'
import { StatusPill } from './ui'
import { flashcardWrites } from './flashcardApi'
import { FlashcardSetDialog } from './FlashcardSetDialog'

type Meta = { title: string; status: Status; bank: boolean; open?: () => void }

function metaOf(node: TopicNode, openSet?: (id: number) => void) {
  const m = new Map<string, Meta>()
  node.lessons.forEach((l) => m.set(`LESSON:${l.id}`, { title: l.title, status: l.status, bank: false }))
  node.banks?.forEach((b) => m.set(`BANK:${b.id}`, { title: b.title, status: b.status, bank: true }))
  node.flashcardSets?.forEach((f) => m.set(`FLASHCARD:${f.id}`, { title: f.title, status: f.status, bank: false, open: openSet && (() => openSet(f.id)) }))
  return m
}

function ItemRow({ item, meta, draft, setDraft }: { item: LayoutItem; meta?: Meta; draft: Draft; setDraft: (d: Draft) => void }) {
  const at = locate(draft, item)
  const list = at == null ? draft.unsectioned : (draft.sections.find((s) => s.key === at)?.items ?? [])
  const i = list.findIndex((x) => itemKey(x) === itemKey(item))
  const title = meta?.title ?? `Mục ${item.id}`
  return (
    <li className="flex flex-wrap items-center gap-2 py-1 pl-2">
      <Icon src={meta?.bank ? staffIcon.exercises : staffIcon.typeTheory} size={16} className="shrink-0 text-ink-secondary" />
      <span className="min-w-0 flex-1 break-words text-[13px] text-ink">{title}</span>
      {meta && <StatusPill status={meta.status} />}
      {item.kind === 'FLASHCARD' && meta?.open && (
        <Button variant="ghost" aria-label={`Soạn ${title}`} onClick={meta.open}>
          Soạn
        </Button>
      )}
      <IconButton aria-label={`Đưa ${title} lên`} icon={staffIcon.chevronUp} disabled={i <= 0} onClick={() => setDraft(shiftItem(draft, item, -1))} />
      <IconButton aria-label={`Đưa ${title} xuống`} icon={staffIcon.chevronDown} disabled={i < 0 || i >= list.length - 1} onClick={() => setDraft(shiftItem(draft, item, 1))} />
      <Select aria-label={`Phần của ${title}`} value={at ?? ''} onChange={(e) => setDraft(moveItem(draft, item, e.target.value || null))} className="w-40">
        {draft.sections.map((s) => (
          <option key={s.key} value={s.key}>
            {s.title.trim() || 'Phần chưa đặt tên'}
          </option>
        ))}
        <option value="">Chưa xếp</option>
      </Select>
    </li>
  )
}

type CardProps = { s: DraftSection; idx: number; draft: Draft; setDraft: (d: Draft) => void; metas: Map<string, Meta>; error?: string; lockDuplicate: boolean; onDuplicate: () => void; onAddSet: () => void }

function SectionCard({ s, idx, draft, setDraft, metas, error, lockDuplicate, onDuplicate, onAddSet }: CardProps) {
  const label = s.title.trim() || `phần ${idx + 1}`
  const hidden = s.items.length > 0 && !s.items.some((i) => metas.get(itemKey(i))?.status === 'PUBLISHED')
  return (
    <section aria-label={`Phần ${label}`} className="flex flex-col gap-2 rounded-[10px] border border-line p-3">
      <div className="flex flex-wrap items-center gap-2">
        <input
          aria-label="Tên phần"
          aria-invalid={error ? true : undefined}
          value={s.title}
          maxLength={200}
          onChange={(e) => setDraft(updateSection(draft, s.key, { title: e.target.value }))}
          className="min-h-11 min-w-0 flex-1 rounded-[8px] max-md:basis-full border border-line-input bg-surface px-3 text-[14px] text-ink md:min-h-9"
        />
        <Select aria-label={`Kỹ năng của ${label}`} value={s.skill ?? ''} onChange={(e) => setDraft(updateSection(draft, s.key, { skill: e.target.value || null }))} className="w-36">
          <option value="">Không chọn</option>
          {PRACTICE_SKILLS.map(([k, v]) => (
            <option key={k} value={k}>
              {v}
            </option>
          ))}
        </Select>
        <IconButton aria-label={`Đưa phần ${label} lên`} icon={staffIcon.chevronUp} disabled={idx === 0} onClick={() => setDraft(shiftSection(draft, s.key, -1))} />
        <IconButton aria-label={`Đưa phần ${label} xuống`} icon={staffIcon.chevronDown} disabled={idx === draft.sections.length - 1} onClick={() => setDraft(shiftSection(draft, s.key, 1))} />
        <IconButton aria-label={`Nhân bản phần ${label}`} icon={staffIcon.copy} disabled={lockDuplicate || s.id == null} onClick={onDuplicate} />
        <IconButton aria-label={`Xóa phần ${label}`} icon={staffIcon.delete} disabled={s.items.length > 0} onClick={() => setDraft(removeSection(draft, s.key))} />
      </div>
      {error && <p role="alert" className="text-xs font-bold text-danger-fg">{error}</p>}
      {s.items.length > 0 && <p className="text-xs text-ink-muted">Chuyển hết mục trước khi xóa</p>}
      {hidden && <p className="text-xs text-ink-muted">Học viên chưa thấy</p>}
      <div>
        <Button variant="ghost" icon={staffIcon.plus} aria-label={`Thêm bộ thẻ vào ${label}`} disabled={lockDuplicate || s.id == null} onClick={onAddSet}>
          Thêm bộ thẻ
        </Button>
      </div>
      {s.items.length > 0 && (
        <ul className="flex flex-col divide-y divide-line">
          {s.items.map((it) => (
            <ItemRow key={itemKey(it)} item={it} meta={metas.get(itemKey(it))} draft={draft} setDraft={setDraft} />
          ))}
        </ul>
      )}
    </section>
  )
}

function Templates({ draft, setDraft }: { draft: Draft; setDraft: (d: Draft) => void }) {
  const [skill, setSkill] = useState('LISTENING')
  const apply = (t: Template) => setDraft(applyTemplate(draft, t, skill))
  return (
    <div className="flex flex-wrap items-center gap-2 rounded-[10px] bg-page p-3">
      <span className="text-[13px] font-bold text-ink">Tạo nhanh</span>
      <Button onClick={() => apply('FULL')}>Toàn diện</Button>
      <Button onClick={() => apply('BOOK')}>Theo sách</Button>
      <Select aria-label="Kỹ năng cho mẫu một kỹ năng" value={skill} onChange={(e) => setSkill(e.target.value)} className="w-32">
        {PRACTICE_SKILLS.map(([k, v]) => (
          <option key={k} value={k}>
            {v}
          </option>
        ))}
      </Select>
      <Button onClick={() => apply('SKILL')}>Một kỹ năng</Button>
    </div>
  )
}

const DUPLICATED = 'Đã nhân bản. Bản sao đang ở dạng nháp.'

function Editor({ node, notice, onClose, onReload, onOpenSet }: { node: TopicNode; notice?: string; onClose: () => void; onReload: (notice?: string) => Promise<void>; onOpenSet: (id: number) => void }) {
  const [draft, setDraft] = useState(() => fromLayout(node.layout))
  const [reloading, setReloading] = useState(false)
  const [reloadError, setReloadError] = useState<unknown>(null)
  const version = node.layout?.version ?? 0
  const save = useCmsWrite((b: ReturnType<typeof toBody>) => cmsWrites.putLayout(node.topic.id, b))
  const duplicate = useCmsWrite((sectionId: number) => cmsWrites.duplicateSection(node.topic.id, sectionId, version))
  const errors = titleErrors(draft)
  const dirty = isDirty(draft, node.layout)
  // mở màn soạn thẻ rồi đóng sẽ đọc lại cây, nên chỉ cho mở khi không còn thay đổi chưa lưu
  const metas = metaOf(node, dirty ? undefined : onOpenSet)
  const addSet = useCmsWrite((sectionId: number) => flashcardWrites.create(node.topic.id, 'Thẻ từ', sectionId))
  const createSet = (sectionId: number) => addSet.mutate(sectionId, { onSuccess: (v) => void reload().then(() => onOpenSet(v.set.id)) })
  const writeError = duplicate.error ?? addSet.error ?? save.error
  const stale = writeError instanceof ApiError && writeError.status === 409 && writeError.code === 'layout_changed'
  const busy = save.isPending || duplicate.isPending || addSet.isPending || reloading

  const submit = () => {
    duplicate.reset() // lỗi nhân bản cũ không được che lỗi lưu (409 cần nút Tải lại)
    save.mutate(toBody(draft, version), { onSuccess: onClose })
  }
  // Sau khi nhân bản: đọc lại cây để popup hiện bố cục mới (phần chưa lưu thì không có vì nút bị khóa).
  const copySection = (id: number) => duplicate.mutate(id, { onSuccess: () => void reload(DUPLICATED) })
  const reload = async (note?: string) => {
    setReloading(true)
    setReloadError(null)
    try {
      await onReload(note)
    } catch (e) {
      setReloadError(e)
    } finally {
      setReloading(false)
    }
  }
  const requestClose = () => confirmDiscard(dirty) && onClose()

  return (
    <AdminDialog title="Sắp xếp nội dung" subtitle={node.topic.title} onClose={requestClose} busy={busy} wide>
      <fieldset disabled={busy} className="flex min-w-0 flex-col gap-3">
        {draft.sections.length === 0 && <Templates draft={draft} setDraft={setDraft} />}
        {draft.sections.map((s, i) => (
          <SectionCard key={s.key} s={s} idx={i} draft={draft} setDraft={setDraft} metas={metas} error={errors[s.key]}
            lockDuplicate={busy || dirty} onDuplicate={() => s.id != null && copySection(s.id)} onAddSet={() => s.id != null && createSet(s.id)} />
        ))}
        <div>
          <Button variant="ghost" icon={staffIcon.plus} onClick={() => setDraft(addSection(draft))}>
            Thêm phần
          </Button>
        </div>
        <section aria-label="Chưa xếp" className="flex flex-col gap-1 rounded-[10px] border border-dashed border-line p-3">
          <h3 className="text-[13px] font-extrabold text-ink">Chưa xếp</h3>
          {draft.unsectioned.length === 0 ? (
            <p className="text-xs text-ink-muted">Không có mục nào.</p>
          ) : (
            <ul className="flex flex-col divide-y divide-line">
              {draft.unsectioned.map((it) => (
                <ItemRow key={itemKey(it)} item={it} meta={metas.get(itemKey(it))} draft={draft} setDraft={setDraft} />
              ))}
            </ul>
          )}
        </section>
        {dirty && draft.sections.some((s) => s.id != null) && <p className="text-xs text-ink-muted">Lưu trước khi nhân bản</p>}
        {notice && !dirty && <p role="status" className="text-[13px] font-bold text-ink">{notice}</p>}
        {writeError != null &&
          (stale ? (
            <div role="alert" className="flex flex-wrap items-center gap-3 font-bold text-danger-fg">
              <span>{(writeError as ApiError).message}</span>
              <Button disabled={reloading} onClick={() => void reload()}>
                Tải lại
              </Button>
              {reloadError != null && <WriteError error={reloadError} onRetry={() => void reload()} />}
            </div>
          ) : (
            <WriteError error={writeError} onRetry={() => { save.reset(); duplicate.reset(); addSet.reset() }} />
          ))}
        {!stale && reloadError != null && <WriteError error={reloadError} onRetry={() => void reload()} />}
        <div className="flex justify-end gap-2">
          <Button onClick={requestClose} disabled={busy}>
            Hủy
          </Button>
          <Button variant="primary" disabled={busy || !dirty || Object.keys(errors).length > 0} onClick={submit}>
            {save.isPending ? 'Đang lưu…' : 'Lưu'}
          </Button>
        </div>
      </fieldset>
    </AdminDialog>
  )
}

// Popup soạn phần học của một chủ đề (D-226). "Tải lại" đọc lại cây và bỏ bản nháp.
export function TopicLayoutDialog({ courseId, node, onClose }: { courseId: string; node: TopicNode; onClose: () => void }) {
  const tree = useCourseTree(courseId)
  const [seed, setSeed] = useState<{ node: TopicNode; epoch: number; notice?: string }>({ node, epoch: 0 })
  const reload = async (notice?: string) => {
    // throwOnError: đọc lỗi thì báo, không dựng lại popup từ cây cũ còn trong bộ nhớ
    const fresh = (await tree.refetch({ throwOnError: true })).data?.levels.flatMap((l) => l.topics).find((t) => t.topic.id === node.topic.id)
    if (fresh) setSeed((s) => ({ node: fresh, epoch: s.epoch + 1, notice }))
  }
  const [openSet, setOpenSet] = useState<number | null>(null)
  return (
    <>
      <Editor key={seed.epoch} node={seed.node} notice={seed.notice} onClose={onClose} onReload={reload} onOpenSet={setOpenSet} />
      {openSet != null && (
        <FlashcardSetDialog
          setId={openSet}
          lessons={seed.node.lessons}
          onClose={() => {
            setOpenSet(null)
            void reload()
          }}
        />
      )}
    </>
  )
}
