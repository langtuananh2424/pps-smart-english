import { useState, type FormEvent } from 'react'
import { ButtonLink, Button, Card, DataTable, FilterBar, PageHeader, Select, Status, staffIcon, labelClass } from '../../../../components/staff'
import { Loading, RetryError } from '../../ui'
import type { PlacementKind } from '../questions/types'
import { examApi, useCourseTree, useCourses, useExamWrite, usePlacementBanks, useTopicBanks, type Bank } from './api'
import { bankPath, ErrorText, Field } from './ui'

type Filter = '' | 'PLACEMENT' | 'COURSE'

interface Row {
  bank: Bank
  kind: string
}

function CreatePlacement() {
  const [title, setTitle] = useState('')
  const [minutes, setMinutes] = useState('')
  const [kind, setKind] = useState<PlacementKind>('IELTS')
  const create = useExamWrite(examApi.createPlacement)
  const mins = Number(minutes)
  const valid = title.trim() !== '' && mins > 0
  const submit = (e: FormEvent) => {
    e.preventDefault()
    if (!valid) return
    create.mutate(
      { title: title.trim(), timeLimitSec: Math.round(mins * 60), kind },
      {
        onSuccess: () => {
          setTitle('')
          setMinutes('')
          setKind('IELTS')
        },
      },
    )
  }
  return (
    <form onSubmit={submit}>
      <Card
        title="Tạo đề đầu vào"
        action={
          <Button type="submit" variant="primary" disabled={!valid || create.isPending}>
            Tạo đề
          </Button>
        }
      >
        <div className="flex flex-col gap-3 md:flex-row">
          <Field label="Tên đề" value={title} onChange={(e) => setTitle(e.target.value)} maxLength={200} />
          <label className="flex min-w-0 flex-1 flex-col gap-1.5">
            <span className={labelClass}>Dạng đề</span>
            <Select value={kind} onChange={(e) => setKind(e.target.value as PlacementKind)}>
              <option value="IELTS">IELTS</option>
              <option value="CEFR">CEFR</option>
            </Select>
          </label>
          <Field label="Thời gian làm bài (phút)" type="number" min={1} step="any" value={minutes} onChange={(e) => setMinutes(e.target.value)} />
        </div>
        <ErrorText error={create.error} />
      </Card>
    </form>
  )
}

// FR-ADM-06 (Figma 482:16872): danh sách đề đầu vào và đề thi khóa.
export function ExamListPage() {
  const [filter, setFilter] = useState<Filter>('')
  const [courseId, setCourseId] = useState('')
  const placement = usePlacementBanks()
  const courses = useCourses()
  const tree = useCourseTree(courseId)
  const topics = tree.data?.levels.flatMap((l) => l.topics.map((t) => t.topic)) ?? []
  const exams = useTopicBanks(topics.map((t) => t.id))
  const topicNames = new Map(topics.map((t) => [t.id, t.title]))

  const showPlacement = filter !== 'COURSE'
  const showCourse = filter !== 'PLACEMENT' && !!courseId
  const rows: Row[] = [
    ...(showPlacement ? (placement.data ?? []).map((bank) => ({ bank, kind: `Đầu vào · ${bank.placementKind}` })) : []),
    ...(showCourse ? exams.banks.map((bank) => ({ bank, kind: `Trong khóa${bank.topicId && topicNames.get(bank.topicId) ? ` · ${topicNames.get(bank.topicId)}` : ''}` })) : []),
  ]
  const error = (showPlacement && placement.isError ? placement : null) ?? (showCourse && (tree.error ?? exams.error) ? tree : null)
  const pending = (showPlacement && placement.isPending) || (showCourse && (tree.isPending || exams.pending))

  return (
    <div className="flex flex-col gap-4">
      <PageHeader
        title="Quản lý đề thi"
        subtitle={placement.data ? `${placement.data.length} đề đầu vào` : 'Đề đầu vào và đề trong khóa.'}
        actions={
          <ButtonLink to="/quan-tri/cms/de-thi/quy-doi" icon={staffIcon.settings}>
            Quy đổi điểm
          </ButtonLink>
        }
      />
      <FilterBar>
        <Select aria-label="Loại đề" className="w-44" value={filter} onChange={(e) => setFilter(e.target.value as Filter)}>
          <option value="">Loại đề</option>
          <option value="PLACEMENT">Đầu vào</option>
          <option value="COURSE">Trong khóa</option>
        </Select>
        {filter !== 'PLACEMENT' && (
          <Select aria-label="Khóa học" className="w-64" value={courseId} onChange={(e) => setCourseId(e.target.value)}>
            <option value="">Khóa học</option>
            {courses.data?.map((c) => (
              <option key={c.id} value={c.id}>
                {c.title}
              </option>
            ))}
          </Select>
        )}
      </FilterBar>
      {courses.isError && <RetryError error={courses.error} onRetry={() => courses.refetch()} />}
      {pending ? (
        <Loading />
      ) : error ? (
        <RetryError error={error.error} onRetry={() => error.refetch()} />
      ) : (
        <DataTable
          caption="Đề thi"
          rows={rows}
          rowKey={(r) => r.bank.id}
          rowHref={(r) => bankPath(r.bank.id)}
          empty={<p className="py-3 font-semibold text-ink-secondary">{filter === 'COURSE' && !courseId ? 'Chọn khóa học để xem đề trong khóa.' : 'Chưa có đề nào.'}</p>}
          columns={[
            { key: 'title', header: 'Tên đề', render: (r) => r.bank.title },
            { key: 'kind', header: 'Loại', render: (r) => r.kind },
            { key: 'status', header: 'Trạng thái', width: 'w-36', render: (r) => <Status tone={r.bank.status === 'PUBLISHED' ? 'success' : 'neutral'}>{r.bank.status === 'PUBLISHED' ? 'Xuất bản' : 'Nháp'}</Status> },
          ]}
        />
      )}
      <p className="text-xs text-ink-muted">Đề thi khóa là bộ ở chế độ Thi của từng topic; tạo bộ mới ở màn Ngân hàng câu hỏi.</p>
      {showPlacement && <CreatePlacement />}
    </div>
  )
}
