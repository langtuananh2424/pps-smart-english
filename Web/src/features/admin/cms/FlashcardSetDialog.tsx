import { useState } from 'react'
import { Button, Field, Select } from '../../../components/staff'
import { FlashcardFace } from '../../flashcards/FlashcardFace'
import { AdminDialog } from '../AdminDialog'
import { Loading, RetryError, WriteError } from '../ui'
import { cmsWrites, useCmsWrite, useGlossary, type LessonView } from './api'
import { DeleteConfirm } from './DeleteConfirm'
import { flashcardWrites, useFlashcardSet, type FlashcardSetView } from './flashcardApi'
import { FlashcardRow } from './FlashcardRow'
import { VocabPracticeCard } from './VocabPracticeCard'
import { StatusPill } from './ui'

function GlossaryPick({ lessonId, busy, onAdd }: { lessonId: number; busy: boolean; onAdd: (ids: number[]) => void }) {
  const q = useGlossary(lessonId)
  const [picked, setPicked] = useState<Set<number>>(new Set())
  if (q.isPending) return <Loading />
  if (!q.data) return <RetryError error={q.error} onRetry={() => q.refetch()} />
  if (!q.data.length) return <p className="text-xs text-ink-muted">Bài này chưa có giải nghĩa.</p>
  const toggle = (id: number) =>
    setPicked((s) => {
      const next = new Set(s)
      if (!next.delete(id)) next.add(id)
      return next
    })
  return (
    <div className="flex flex-col gap-2">
      <Button variant="ghost" onClick={() => setPicked(new Set(q.data.map((g) => g.id)))}>
        Chọn hết
      </Button>
      <ul className="flex max-h-48 flex-col overflow-y-auto">
        {q.data.map((g) => (
          <li key={g.id}>
            <label className="flex min-h-9 items-center gap-2 text-[13px] text-ink">
              <input type="checkbox" checked={picked.has(g.id)} onChange={() => toggle(g.id)} />
              <span className="min-w-0 break-words">
                {g.phrase}: {g.meaningVi}
              </span>
            </label>
          </li>
        ))}
      </ul>
      <Button
        disabled={busy || !picked.size}
        onClick={() => {
          onAdd([...picked])
          setPicked(new Set())
        }}
      >
        Thêm {picked.size} từ
      </Button>
    </div>
  )
}

function Preview({ cards }: { cards: FlashcardSetView['cards'] }) {
  const [at, setAt] = useState(0)
  const [flipped, setFlipped] = useState(false)
  const card = cards[Math.min(at, cards.length - 1)]
  if (!card) return <p className="text-xs text-ink-muted">Chưa có thẻ.</p>
  const go = (dir: number) => {
    setAt((Math.min(at, cards.length - 1) + dir + cards.length) % cards.length)
    setFlipped(false)
  }
  return (
    <section aria-label="Xem trước" className="mx-auto flex w-full max-w-sm flex-col gap-2">
      <FlashcardFace card={card} flipped={flipped} onFlip={() => setFlipped((f) => !f)} />
      <div className="flex justify-center gap-2">
        <Button onClick={() => go(-1)}>Thẻ trước</Button>
        <Button onClick={() => go(1)}>Thẻ sau</Button>
      </div>
    </section>
  )
}

function Editor({ view, lessons, onClose }: { view: FlashcardSetView; lessons: LessonView[]; onClose: () => void }) {
  const { set, cards } = view
  const [title, setTitle] = useState(set.title)
  const [lessonId, setLessonId] = useState('')
  const [preview, setPreview] = useState(false)
  const [deleting, setDeleting] = useState(false)
  const published = set.status === 'PUBLISHED'
  const write = useCmsWrite((task: () => Promise<unknown>) => task())
  const run = (task: () => Promise<unknown>) => write.mutate(task)
  const move = (i: number, dir: -1 | 1) => {
    const ids = cards.map((c) => c.id)
    ;[ids[i], ids[i + dir]] = [ids[i + dir], ids[i]]
    run(() => flashcardWrites.reorder(set.id, ids))
  }

  return (
    <AdminDialog title="Bộ thẻ từ" subtitle={<StatusPill status={set.status} />} onClose={onClose} busy={write.isPending} large>
      <div className="flex flex-wrap items-center gap-2">
        <Field aria-label="Tên bộ thẻ" value={title} maxLength={200} onChange={(e) => setTitle(e.target.value)} className="min-w-0 flex-1" />
        <Button disabled={write.isPending || !title.trim() || title === set.title} onClick={() => run(() => flashcardWrites.rename(set.id, title))}>
          Lưu tên
        </Button>
        <Button onClick={() => setPreview((v) => !v)}>{preview ? 'Ẩn xem trước' : 'Xem trước'}</Button>
        <Button variant="primary" disabled={write.isPending} onClick={() => run(() => cmsWrites.setPublished('flashcard-sets', set.id, !published))}>
          {published ? 'Gỡ xuất bản' : 'Xuất bản'}
        </Button>
        <Button variant="danger" onClick={() => setDeleting(true)}>
          Xóa bộ
        </Button>
      </div>
      {deleting && (
        <DeleteConfirm
          kind="flashcard-sets"
          id={set.id}
          title={set.title}
          published={published}
          pending={write.isPending}
          onConfirm={() => write.mutate(() => cmsWrites.remove('flashcard-sets', set.id), { onSuccess: onClose })}
          onCancel={() => setDeleting(false)}
          className="rounded-[10px] p-2"
        />
      )}
      {write.isError && <WriteError error={write.error} onRetry={() => write.reset()} />}
      {preview && <Preview cards={cards} />}
      {view.practice && (
        <VocabPracticeCard
          setId={set.id}
          enabled={!!set.practiceEnabled}
          cardCount={cards.length}
          data={view.practice}
          busy={write.isPending}
          onToggle={(on) => run(() => flashcardWrites.setPractice(set.id, on))}
        />
      )}

      {cards.map((c, i) => (
        // key gồm nội dung: máy chủ trả bản đã chuẩn hóa thì dòng dựng lại theo đó
        <FlashcardRow
          key={`${c.id}-${JSON.stringify([c.word, c.partOfSpeech, c.pronunciation, c.meaning, c.example, c.audioAssetId, c.imageAssetId])}`}
          card={c}
          label={`Thẻ ${i + 1}`}
          note={view.practice?.badExampleCardIds.includes(c.id) ? 'Ví dụ không chứa đúng từ này nên không dùng cho Điền từ.' : undefined}
          first={i === 0}
          last={i === cards.length - 1}
          onSave={(b) => write.mutateAsync(() => flashcardWrites.updateCard(set.id, c.id, b))}
          onDelete={() => run(() => flashcardWrites.deleteCard(set.id, c.id))}
          onMove={(dir) => move(i, dir)}
        />
      ))}
      <FlashcardRow label="Thẻ mới" onSave={(b) => write.mutateAsync(() => flashcardWrites.addCard(set.id, b))} />

      <section aria-label="Lấy từ giải nghĩa" className="flex flex-col gap-2 rounded-[10px] border border-dashed border-line p-3">
        <h3 className="text-[13px] font-extrabold text-ink">Lấy từ giải nghĩa</h3>
        <Select aria-label="Bài giảng" value={lessonId} onChange={(e) => setLessonId(e.target.value)}>
          <option value="">Chọn bài giảng</option>
          {lessons.map((l) => (
            <option key={l.id} value={l.id}>
              {l.title}
            </option>
          ))}
        </Select>
        {lessonId && (
          <GlossaryPick key={lessonId} lessonId={Number(lessonId)} busy={write.isPending} onAdd={(ids) => run(() => flashcardWrites.copyGlossary(set.id, Number(lessonId), ids))} />
        )}
      </section>
    </AdminDialog>
  )
}

export function FlashcardSetDialog({ setId, lessons, onClose }: { setId: number; lessons: LessonView[]; onClose: () => void }) {
  const q = useFlashcardSet(setId)
  if (q.data) return <Editor view={q.data} lessons={lessons} onClose={onClose} />
  return (
    <AdminDialog title="Bộ thẻ từ" onClose={onClose}>
      {q.isPending ? <Loading /> : <RetryError error={q.error} onRetry={() => q.refetch()} />}
    </AdminDialog>
  )
}
