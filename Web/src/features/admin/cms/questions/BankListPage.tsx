import { useQueryClient } from '@tanstack/react-query'
import { useMemo, useState } from 'react'
import { Button, PageHeader, Pager, SearchInput, staffIcon, useListParams } from '../../../../components/staff'
import { PAGE_SIZE } from '../../api'
import { Loading, RetryError, WriteError } from '../../ui'
import { bankWrites, send, useCmsWrite, useCourses, useCourseTree } from './api'
import { BankCards, QUICK_FILTERS, bankMenuItems, filterParams } from './BankCards'
import { useBankCounts, useCountLookup } from './bankCounts'
import { useBankSearch, type BankSearchItem } from './bankSearch'
import { BankForm } from './BankForm'
import { BankTopicTree, SkillChip } from './BankTopicTree'
import { DeleteConfirm } from '../DeleteConfirm'
import type { BankDetail, BankView, LessonView } from './types'

// FR-ADM-02, D-213: cây Khóa học → Cấp độ → Chủ đề bên trái, các bộ của chủ đề đang chọn bên phải.
// Có từ khóa thì tìm bộ trên mọi khóa; chưa chọn chủ đề thì hiện các bộ mới tạo gần đây (sắp theo id giảm dần).
export function BankListPage() {
  const qc = useQueryClient()
  const f = useListParams({ q: '', course: '', topic: '', loc: 'ALL' })
  const { q: query, course, topic, loc: quick } = f.params
  const [form, setForm] = useState<'new' | BankView | null>(null)
  const [formLessons, setFormLessons] = useState<LessonView[] | undefined>()
  const [treeFilter, setTreeFilter] = useState('')
  const [sheet, setSheet] = useState(false)
  const [deleting, setDeleting] = useState<BankSearchItem | null>(null)
  const [loadErr, setLoadErr] = useState<unknown>(null)
  const courses = useCourses()
  const tree = useCourseTree(course)
  const counts = useCountLookup(useBankCounts().data)
  // Đang tìm theo tên thì bỏ lọc khóa/chủ đề để thấy kết quả mọi khóa.
  const search = useBankSearch({ q: query, courseId: query ? '' : course, topicId: query ? '' : topic, ...filterParams(quick) }, f.page)
  const toggle = useCmsWrite((b: BankSearchItem) => bankWrites.setPublished(b.id, b.status !== 'PUBLISHED'))
  const remove = useCmsWrite((b: BankSearchItem) => bankWrites.remove(b.id))

  const current = useMemo(() => {
    for (const l of tree.data?.levels ?? []) for (const t of l.topics) if (String(t.topic.id) === topic) return { ...t.topic, lessons: t.lessons }
    return undefined
  }, [tree.data, topic])
  const courseTitle = courses.data?.data.find((c) => String(c.id) === course)?.title ?? tree.data?.course.title
  const banks = search.data?.data ?? []
  const viewing = !query && !!topic

  const pickTopic = (c: number, t: number) => {
    setForm(null)
    setSheet(false)
    f.reset({ course: String(c), topic: String(t), loc: quick }, false)
  }
  // Dòng danh sách chưa có đủ thuộc tính (thời gian, nghe, ngưỡng đạt...): lấy bộ đầy đủ rồi mở form.
  const edit = async (r: BankSearchItem) => {
    setLoadErr(null)
    try {
      const d = await qc.fetchQuery({ queryKey: ['admin', 'cms', 'bank', String(r.id)], queryFn: () => send<BankDetail>('GET', `/banks/${r.id}`), staleTime: 0 })
      setFormLessons(d.topicLessons)
      setForm(d.bank)
    } catch (e) {
      setLoadErr(e)
    }
  }
  const heading = query ? 'Kết quả tìm kiếm' : viewing ? `${courseTitle ?? '…'} › ${current?.title ?? '…'}` : course ? (courseTitle ?? '…') : 'Mới tạo gần đây'

  return (
    <div className="flex flex-col gap-4">
      <PageHeader title="Ngân hàng câu hỏi" subtitle="Chọn chủ đề bên trái để xem và tạo bộ câu hỏi, hoặc tìm theo tên bộ trên mọi khóa học." />
      {courses.isError && <RetryError error={courses.error} onRetry={() => courses.refetch()} />}
      <div className="flex flex-col gap-4 md:flex-row md:items-start">
        <Button variant="secondary" className="min-h-12 md:hidden" onClick={() => setSheet(true)}>Chọn chủ đề</Button>
        <aside
          aria-label="Chọn chủ đề"
          className={
            sheet
              ? 'fixed inset-x-0 bottom-0 z-40 flex max-h-[85vh] flex-col gap-2 overflow-y-auto rounded-t-[16px] border border-line bg-surface p-3 shadow-lg md:static md:max-h-none md:w-[340px] md:shrink-0 md:rounded-[12px] md:p-3 md:shadow-none'
              : 'hidden md:sticky md:top-4 md:block md:max-h-[calc(100vh-2rem)] md:w-[340px] md:shrink-0 md:overflow-y-auto md:rounded-[12px] md:border md:border-line md:bg-surface md:p-3'
          }
        >
          <Button variant="ghost" className="min-h-12 self-end md:hidden" onClick={() => setSheet(false)}>Đóng</Button>
          <BankTopicTree courses={courses.data?.data ?? []} counts={counts} course={course} topic={topic} filter={treeFilter} onFilter={setTreeFilter} onPick={pickTopic} />
        </aside>

        <section className="flex min-w-0 flex-1 flex-col gap-3">
          <div className="flex flex-wrap items-center gap-3">
            <h2 className="min-w-0 flex-1 text-[18px] font-bold text-ink">{heading}</h2>
            {viewing && <SkillChip skill={current?.skill} />}
            {viewing && !form && (
              <Button variant="primary" icon={staffIcon.plus} className="min-h-12 md:min-h-0" onClick={() => { setFormLessons(undefined); setForm('new') }}>Tạo bộ</Button>
            )}
          </div>
          <SearchInput aria-label="Tìm bộ câu hỏi" maxLength={100} placeholder="Tìm theo tên bộ" value={f.text} onChange={(e) => f.setText(e.target.value)} className="w-full md:w-[320px]" />
          <div role="group" aria-label="Lọc nhanh" className="flex flex-wrap gap-2">
            {QUICK_FILTERS.map((x) => (
              <button
                key={x.key}
                type="button"
                aria-pressed={quick === x.key}
                onClick={() => f.set('loc', x.key)}
                className={`min-h-12 rounded-full border px-4 text-[14px] font-semibold md:min-h-9 ${quick === x.key ? 'border-brand-strong bg-brand-strong text-white' : 'border-line bg-surface text-ink hover:bg-brand-soft'}`}
              >
                {x.label}
              </button>
            ))}
          </div>
          {tree.isError && <RetryError error={tree.error} onRetry={() => tree.refetch()} />}

          {form && (
            <BankForm
              key={form === 'new' ? 'new' : form.id}
              bank={form === 'new' ? undefined : form}
              topicId={form === 'new' ? Number(topic) : form.topicId}
              lessons={formLessons ?? current?.lessons}
              onDone={() => setForm(null)}
              onCancel={() => setForm(null)}
            />
          )}
          {loadErr != null && <WriteError error={loadErr} />}
          {toggle.isError && <WriteError error={toggle.error} />}
          {remove.isError && <WriteError error={remove.error} />}
          {deleting && (
            <DeleteConfirm kind="banks" id={deleting.id} title={`bộ "${deleting.title}"`} published={deleting.status === 'PUBLISHED'} pending={remove.isPending} className="rounded-[8px] px-3 py-2"
              onConfirm={() => { remove.mutate(deleting); setDeleting(null) }} onCancel={() => setDeleting(null)} />
          )}
          {search.isPending ? (
            <Loading />
          ) : search.isError ? (
            <RetryError error={search.error} onRetry={() => search.refetch()} />
          ) : banks.length === 0 ? (
            <p className="py-3 font-bold text-ink-secondary">Không có bộ câu hỏi nào khớp</p>
          ) : (
            // Đang đổi chủ đề hay trang: danh sách cũ mờ đi để không tưởng là kết quả mới.
            <div aria-busy={search.isPlaceholderData} className={search.isPlaceholderData ? 'opacity-50' : undefined}>
              <BankCards
                banks={banks}
                showPath={!viewing}
                menu={(b) => bankMenuItems(b, { edit: () => void edit(b), toggle: () => toggle.mutate(b), remove: () => setDeleting(b), toggling: toggle.isPending, removing: remove.isPending })}
              />
            </div>
          )}
          <Pager page={f.page} size={PAGE_SIZE} total={search.data?.total} busy={search.isPlaceholderData} onPage={f.setPage} />
        </section>
      </div>
    </div>
  )
}
