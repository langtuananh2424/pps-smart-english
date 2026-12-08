import { useMemo, useState } from 'react'
import { useSearchParams } from 'react-router'
import { Button, DataTable, FilterBar, PageHeader, SearchInput, Select, Status, staffIcon } from '../../../../components/staff'
import { Loading, RetryError, WriteError } from '../../ui'
import { bankWrites, useBanks, useCmsWrite, useCourses, useCourseTree } from './api'
import { DeleteConfirm } from '../DeleteConfirm'
import { BankForm } from './BankForm'
import type { BankView } from './types'

const MODE = { PRACTICE: 'Luyện tập', EXAM: 'Thi' }

// FR-ADM-02: chọn khóa, topic rồi quản lý các bộ câu hỏi của topic đó.
export function BankListPage() {
  const [params, setParams] = useSearchParams()
  const course = params.get('course') ?? ''
  const topic = params.get('topic') ?? ''
  const [form, setForm] = useState<'new' | BankView | null>(null)
  const [q, setQ] = useState('')
  const [deleting, setDeleting] = useState<BankView | null>(null)
  const courses = useCourses()
  const tree = useCourseTree(course)
  const banks = useBanks(topic)
  const toggle = useCmsWrite((b: BankView) => bankWrites.setPublished(b.id, b.status !== 'PUBLISHED'))
  const remove = useCmsWrite((b: BankView) => bankWrites.remove(b.id))

  const topics = useMemo(() => tree.data?.levels.flatMap((l) => l.topics.map((t) => ({ ...t.topic, level: l.level.title, lessons: t.lessons }))) ?? [], [tree.data])
  const current = topics.find((t) => String(t.id) === topic)
  const shown = banks.data?.filter((b) => b.title.toLowerCase().includes(q.trim().toLowerCase()))
  const pick = (next: Record<string, string>) => {
    setForm(null)
    setParams(next)
  }

  return (
    <div className="flex flex-col gap-4">
      <PageHeader
        title="Ngân hàng câu hỏi"
        subtitle={banks.data ? `${banks.data.length} bộ trong topic` : 'Chọn khóa học và topic để biên tập.'}
        actions={topic && <Button variant="primary" icon={staffIcon.plus} onClick={() => setForm('new')}>Thêm bộ</Button>}
      />
      {courses.isError && <RetryError error={courses.error} onRetry={() => courses.refetch()} />}
      <FilterBar>
        <Select aria-label="Khóa học" className="w-64" value={course} onChange={(e) => pick(e.target.value ? { course: e.target.value } : {})}>
          <option value="">Khóa học</option>
          {courses.data?.data.map((c) => (
            <option key={c.id} value={c.id}>
              {c.title}
            </option>
          ))}
        </Select>
        <Select aria-label="Topic" className="w-72" value={topic} disabled={!course || tree.isPending} onChange={(e) => pick({ course, ...(e.target.value ? { topic: e.target.value } : {}) })}>
          <option value="">Topic</option>
          {topics.map((t) => (
            <option key={t.id} value={t.id}>
              {t.level} › {t.title}
            </option>
          ))}
        </Select>
        {topic && <SearchInput aria-label="Tìm bộ câu hỏi" placeholder="Tìm theo tên bộ" value={q} onChange={(e) => setQ(e.target.value)} className="w-[260px]" />}
      </FilterBar>
      {tree.isError && <RetryError error={tree.error} onRetry={() => tree.refetch()} />}

      {topic && (
        <>
          {form && (
            <BankForm
              key={form === 'new' ? 'new' : form.id}
              bank={form === 'new' ? undefined : form}
              topicId={Number(topic)}
              lessons={current?.lessons}
              onDone={() => setForm(null)}
              onCancel={() => setForm(null)}
            />
          )}
          {toggle.isError && <WriteError error={toggle.error} />}
          {remove.isError && <WriteError error={remove.error} />}
          {deleting && (
            <DeleteConfirm kind="banks" id={deleting.id} title={`bộ "${deleting.title}"`} published={deleting.status === 'PUBLISHED'} pending={remove.isPending} className="rounded-[8px] px-3 py-2"
              onConfirm={() => { remove.mutate(deleting); setDeleting(null) }} onCancel={() => setDeleting(null)} />
          )}
          {banks.isPending ? (
            <Loading />
          ) : banks.isError ? (
            <RetryError error={banks.error} onRetry={() => banks.refetch()} />
          ) : (
            <DataTable
              caption="Bộ câu hỏi"
              rows={shown ?? []}
              rowKey={(b) => b.id}
              rowHref={(b) => `/quan-tri/cms/ngan-hang/${b.id}`}
              rowMenuLabel={(b) => `Thao tác bộ ${b.title}`}
              empty={<p className="py-3 font-bold text-ink-secondary">Chưa có bộ câu hỏi nào.</p>}
              columns={[
                { key: 'title', header: 'Tên bộ', render: (b) => b.title },
                { key: 'mode', header: 'Chế độ', render: (b) => `${MODE[b.mode]}${b.isTrial ? ' · Học thử' : ''}` },
                { key: 'count', header: 'Số câu', numeric: true, width: 'w-24', render: (b) => b.questionCount },
                { key: 'status', header: 'Trạng thái', width: 'w-36', render: (b) => <Status tone={b.status === 'PUBLISHED' ? 'success' : 'neutral'}>{b.status === 'PUBLISHED' ? 'Xuất bản' : 'Nháp'}</Status> },
              ]}
              rowMenu={(b) => [
                { label: 'Thuộc tính', icon: staffIcon.settings, onSelect: () => setForm(b) },
                { label: b.status === 'PUBLISHED' ? 'Ngừng xuất bản' : 'Xuất bản', icon: b.status === 'PUBLISHED' ? staffIcon.unpublish : staffIcon.check, disabled: toggle.isPending, onSelect: () => !toggle.isPending && toggle.mutate(b) },
                { label: 'Xóa', icon: staffIcon.delete, danger: true, disabled: remove.isPending, onSelect: () => !remove.isPending && setDeleting(b) },
              ]}
            />
          )}
        </>
      )}
    </div>
  )
}
