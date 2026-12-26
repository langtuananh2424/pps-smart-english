import { useState } from 'react'
import { useParams } from 'react-router'
import { ApiError } from '../../lib/api'
import { Button, Card, DataTable, KeyValue, PageHeader, ButtonLink } from '../../components/staff'
import { useMyPermissions } from './api'
import { useActivationLink, useRedemptions } from './commerceApi'
import { LinkStatus, RevokeLinkDialog } from './ActivationLinksPage'
import { fmtTime, Loading, LoadMore, RetryError } from './ui'

const LIST_CRUMB = { label: 'Link kích hoạt', to: '/quan-tri/link-kich-hoat' }

// FR-COM-04, QT-COM-03: chi tiết link và ai đã dùng. Không có mã link (chỉ hiện một lần lúc tạo).
export function ActivationLinkDetailPage() {
  const { id = '' } = useParams()
  const q = useActivationLink(id)
  const used = useRedemptions(id, q.isSuccess)
  const rows = used.data?.pages.flatMap((p) => p.data) ?? []
  const canLookup = useMyPermissions().data?.has('student.view')
  const [revoking, setRevoking] = useState(false)

  if (q.isPending) return <Loading text="Đang tải link kích hoạt…" />
  if (q.error instanceof ApiError && q.error.status === 404) {
    return (
      <>
        <PageHeader title="Link kích hoạt" breadcrumb={[LIST_CRUMB]} />
        <p role="alert" className="font-bold text-ink-secondary">
          Không tìm thấy link kích hoạt.
        </p>
      </>
    )
  }
  if (q.isError) return <RetryError error={q.error} onRetry={() => q.refetch()} title="Không thể tải link kích hoạt" />
  const l = q.data

  return (
    <>
      <PageHeader
        breadcrumb={[LIST_CRUMB, { label: `Link #${l.id}` }]}
        title={`Link #${l.id}`}
        status={<LinkStatus link={l} />}
        subtitle={l.productName}
        actions={
          !l.revokedAt && (
            <Button variant="danger" onClick={() => setRevoking(true)}>
              Thu hồi link
            </Button>
          )
        }
      />
      <Card title="Thông tin link">
        <KeyValue
          items={[
            { label: 'Gói được cấp', value: l.productName },
            { label: 'Đã dùng', value: `${l.usedCount}/${l.maxUses} lượt` },
            { label: 'Hết hạn lúc', value: fmtTime(l.expiresAt) },
            { label: 'Tạo lúc', value: fmtTime(l.createdAt) },
            { label: 'Thu hồi lúc', value: fmtTime(l.revokedAt) },
            { label: 'Ghi chú', value: l.note || '—' },
          ]}
        />
        <p className="mt-3 text-xs text-ink-secondary">Vì lý do bảo mật, link chỉ hiện một lần lúc tạo. Cần gửi lại thì tạo link mới và thu hồi link này.</p>
      </Card>
      <Card title="Người đã dùng link" flush>
        {used.isPending ? (
          <div className="p-4">
            <Loading text="Đang tải người đã dùng…" />
          </div>
        ) : used.isError ? (
          <div className="p-4">
            <RetryError error={used.error} onRetry={() => used.refetch()} title="Không thể tải người đã dùng" />
          </div>
        ) : (
          <DataTable
            bare
            caption="Người đã dùng link"
            rows={rows}
            rowKey={(r) => r.id}
            empty={<p className="px-4 py-3 text-[13px] font-semibold text-ink-secondary">Chưa ai dùng link này.</p>}
            columns={[
              {
                key: 'who',
                header: 'Học viên',
                render: (r) => (
                  <span className="flex min-w-0 flex-col leading-tight">
                    {r.displayName && <span className="truncate font-bold text-ink">{r.displayName}</span>}
                    <span title={r.email} className="truncate text-xs text-ink-secondary">
                      {r.email}
                    </span>
                  </span>
                ),
              },
              { key: 'at', header: 'Kích hoạt lúc', render: (r) => fmtTime(r.redeemedAt) },
              ...(canLookup
                ? [
                    {
                      key: 'lookup',
                      header: 'Hồ sơ',
                      render: (r: (typeof rows)[number]) => (
                        <ButtonLink to={`/quan-tri/hoc-vien/${r.userId}`} variant="ghost" aria-label={`Tra cứu học viên ${r.email}`}>
                          Tra cứu
                        </ButtonLink>
                      ),
                    },
                  ]
                : []),
            ]}
          />
        )}
      </Card>
      {used.hasNextPage && <LoadMore onClick={() => used.fetchNextPage()} busy={used.isFetchingNextPage} />}
      {revoking && <RevokeLinkDialog link={l} onClose={() => setRevoking(false)} onDone={() => setRevoking(false)} />}
    </>
  )
}
