import { ButtonLink, DataTable, FilterBar, PageHeader, Pager, SearchInput, Select, Status, staffIcon, useListParams } from '../../../../components/staff'
import { PRACTICE_SKILLS, skillLabel, skillTone, type PracticeSkill } from '../../../exercises/practiceSets/skills'
import { PAGE_SIZE } from '../../api'
import { Loading, RetryError } from '../../ui'
import { useCourses } from '../questions/api'
import { CMS } from '../ui'
import { usePracticeSetList } from './api'

// Đề luyện tập theo kỹ năng, độc lập với bài tập của bài giảng (#113).
export function PracticeSetListPage() {
  const f = useListParams({ q: '', skill: '', courseId: '', status: '' })
  const courses = useCourses()
  const list = usePracticeSetList(f.params, f.page)
  const rows = list.data?.data ?? []
  return (
    <div className="flex flex-col gap-4">
      <PageHeader
        title="Đề luyện tập"
        subtitle="Đề luyện theo kỹ năng, độc lập với bài tập của bài giảng."
        actions={
          <ButtonLink to={`${CMS}/luyen-tap/moi`} variant="primary" icon={staffIcon.plus}>
            Thêm đề
          </ButtonLink>
        }
      />
      <FilterBar>
        <SearchInput aria-label="Tìm theo tên đề" placeholder="Tìm theo tên đề" value={f.text} onChange={(e) => f.setText(e.target.value)} className="w-[260px]" />
        <Select aria-label="Kỹ năng" className="w-40" value={f.params.skill} onChange={(e) => f.set('skill', e.target.value)}>
          <option value="">Kỹ năng</option>
          {PRACTICE_SKILLS.map(([k, l]) => (
            <option key={k} value={k}>
              {l}
            </option>
          ))}
        </Select>
        <Select aria-label="Khóa học" className="w-56" value={f.params.courseId} onChange={(e) => f.set('courseId', e.target.value)}>
          <option value="">Khóa học</option>
          {courses.data?.data.map((c) => (
            <option key={c.id} value={c.id}>
              {c.title}
            </option>
          ))}
        </Select>
        <Select aria-label="Trạng thái" className="w-40" value={f.params.status} onChange={(e) => f.set('status', e.target.value)}>
          <option value="">Trạng thái</option>
          <option value="DRAFT">Nháp</option>
          <option value="PUBLISHED">Xuất bản</option>
        </Select>
      </FilterBar>
      {list.isPending && <Loading />}
      {list.isError && <RetryError error={list.error} onRetry={() => list.refetch()} />}
      {list.isSuccess && (
        <DataTable
          caption="Đề luyện tập"
          rows={rows}
          rowKey={(s) => s.id}
          rowHref={(s) => `${CMS}/luyen-tap/${s.id}`}
          empty={<p className="py-3 font-bold text-ink-secondary">{Object.values(f.params).some(Boolean) ? 'Không có đề nào khớp bộ lọc.' : 'Chưa có đề luyện tập nào.'}</p>}
          columns={[
            {
              key: 'title',
              header: 'Đề',
              render: (s) => (
                <span className="inline-flex items-center gap-3">
                  {s.thumbnailUrl ? (
                    <img src={s.thumbnailUrl} alt="" className="h-7 w-10 shrink-0 rounded object-cover" />
                  ) : (
                    <span aria-hidden="true" className={`h-7 w-10 shrink-0 rounded ${skillTone[s.skill as PracticeSkill] ?? skillTone.GRAMMAR}`} />
                  )}
                  {s.title}
                </span>
              ),
            },
            { key: 'skill', header: 'Kỹ năng', render: (s) => skillLabel(s.skill) },
            { key: 'content', header: 'Nội dung', render: (s) => `${s.questionCount} câu · ${s.topicCount} chủ đề` },
            { key: 'status', header: 'Trạng thái', width: 'w-36', render: (s) => <Status tone={s.status === 'PUBLISHED' ? 'success' : 'neutral'}>{s.status === 'PUBLISHED' ? 'Xuất bản' : 'Nháp'}</Status> },
          ]}
        />
      )}
      <Pager page={f.page} size={PAGE_SIZE} total={list.data?.total} busy={list.isPlaceholderData} onPage={f.setPage} />
    </div>
  )
}
