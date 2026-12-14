import { useState } from 'react'
import { ApiError } from '../../lib/api'
import { Button, Card, DataTable, PageHeader, Select, Status, type Column } from '../../components/staff'
import { WriteError } from '../admin/ui'
import { useAssignable, useClassDetail, useCreateUnlock, useRevokeUnlock, useUnlocks, type Unlock } from './api'
import { base, classPath, fmtTime } from './format'
import { Recipients, toggled, type Scope } from './Recipients'
import { Confirm, Gate, Labeled, useNum } from './ui'

const MESSAGES: Record<string, string> = {
  not_sequential: 'Khóa này không bật học tuần tự',
  unlock_duplicate: 'Unit này đã được mở',
}
function UnlockError({ error }: { error: unknown }) {
  const msg = error instanceof ApiError && error.status === 409 ? MESSAGES[error.code] : undefined
  return msg ? <p role="alert" className="font-bold text-danger-fg">{msg}</p> : <WriteError error={error} />
}

// #62, FR-CLS-06, D-122: mở sớm Unit cho cả lớp hoặc một số học viên; thu hồi có hộp xác nhận.
export function UnlockPage() {
  const classId = useNum('classId')
  const tree = useAssignable(classId)
  const detail = useClassDetail(classId)
  const unlocks = useUnlocks(classId)
  const create = useCreateUnlock(classId)
  const revoke = useRevokeUnlock(classId)
  const [topicId, setTopicId] = useState(0)
  const [scope, setScope] = useState<Scope>('ALL')
  const [picked, setPicked] = useState(new Set<number>())
  const [confirming, setConfirming] = useState(false)
  const [revoking, setRevoking] = useState<Unlock | null>(null)
  const members = detail.data?.members ?? []
  const topics = tree.data?.topics ?? []
  const title = (id: number) => topics.find((t) => t.topicId === id)?.title ?? `Unit #${id}`
  const who = (u: Unlock) => (u.userId == null ? 'Cả lớp' : (members.find((m) => m.userId === u.userId)?.displayName ?? `Học viên #${u.userId}`))
  const ready = topicId > 0 && (scope === 'ALL' || picked.size > 0)

  const submit = () => create.mutate({ topicId, studentIds: scope === 'ALL' ? [] : [...picked] }, { onSuccess: () => { setConfirming(false); setPicked(new Set()) } })

  const columns: Column<Unlock>[] = [
    { key: 'unit', header: 'Unit', render: (u) => title(u.topicId) },
    { key: 'who', header: 'Người nhận', render: who },
    { key: 'by', header: 'Người mở', render: (u) => u.grantedByName ?? '—' },
    { key: 'at', header: 'Thời điểm', render: (u) => fmtTime(u.grantedAt) },
    {
      key: 'act',
      header: 'Thao tác',
      render: (u) => (u.revokedAt ? <Status>Đã thu hồi</Status> : <Button variant="danger" onClick={() => setRevoking(u)}>Thu hồi</Button>),
    },
  ]
  const cname = detail.data?.info.name

  return (
    <>
      <PageHeader
        title="Mở sớm Unit"
        subtitle={cname ?? 'Cho học viên học trước Unit chưa tới lượt'}
        breadcrumb={[{ label: 'Lớp của tôi', to: base }, { label: cname ?? 'Lớp', to: classPath(classId) }, { label: 'Mở sớm Unit' }]}
      />
      <Card title="Chọn Unit" action={<Button variant="primary" disabled={!ready} onClick={() => setConfirming(true)}>Mở Unit</Button>}>
        <div className="flex flex-col gap-3">
          <p className="text-[13px] text-ink-secondary">Chỉ áp dụng khi khóa bật học tuần tự.</p>
          <Gate q={tree}>
            {() => (
              <Labeled id="unit" label="Unit">
                <Select id="unit" value={topicId} onChange={(e) => setTopicId(Number(e.target.value))} className="sm:max-w-sm">
                  <option value={0}>Chọn Unit</option>
                  {topics.map((t) => <option key={t.topicId} value={t.topicId}>{t.title}</option>)}
                </Select>
              </Labeled>
            )}
          </Gate>
          <Recipients members={members} scope={scope} onScope={setScope} selected={picked} onToggle={(id) => setPicked((s) => toggled(s, id))} />
        </div>
      </Card>
      <Gate q={unlocks}>
        {(list) => (
          <DataTable
            caption="Các lần mở sớm"
            columns={columns}
            rows={list}
            rowKey={(u) => u.id}
            empty={<p className="font-semibold text-ink-secondary">Chưa mở sớm Unit nào.</p>}
          />
        )}
      </Gate>
      {confirming && (
        <Confirm title="Mở sớm Unit?" yes="Mở Unit" busy={create.isPending} onYes={submit} onNo={() => { setConfirming(false); create.reset() }}
          body={`${title(topicId)} sẽ mở cho ${scope === 'ALL' ? 'cả lớp' : `${picked.size} học viên`}.`}
          error={create.isError && <UnlockError error={create.error} />} />
      )}
      {revoking && (
        <Confirm title="Thu hồi lần mở sớm?" yes="Thu hồi" busy={revoke.isPending} onNo={() => { setRevoking(null); revoke.reset() }}
          onYes={() => revoke.mutate(revoking.id, { onSuccess: () => setRevoking(null) })}
          body={`Học viên sẽ không còn học trước ${title(revoking.topicId)}.`}
          error={revoke.isError && <UnlockError error={revoke.error} />} />
      )}
    </>
  )
}
