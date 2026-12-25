import { useState } from 'react'
import { Button, Card, DataTable, FilterBar, PageHeader, SearchInput, Select, Status, staffIcon, type Column, type RowMenuItem } from '../../components/staff'
import { formatDays, formatVnd } from '../checkout/format'
import { BonusDialog } from './BonusDialog'
import { commerceWrites, useCommerceWrite, useLevelOptions, useProducts, type AdminProduct, type LevelOption } from './commerceApi'
import { periodLabel, ProductFormDialog } from './ProductFormDialog'
import { ReasonConfirmDialog } from './ReasonConfirmDialog'
import { Loading, RetryError } from './ui'

type Editing = { product?: AdminProduct; type?: AdminProduct['type']; levelId?: number } | null
const STATUS_LABEL = { ACTIVE: 'Đang bán', INACTIVE: 'Ngừng bán' } as const

const ProductStatus = ({ p }: { p: AdminProduct }) => <Status tone={p.status === 'ACTIVE' ? 'success' : 'neutral'}>{STATUS_LABEL[p.status]}</Status>

// FR-COM-07, FR-COM-01, D-127: cấu hình gói bán theo cấp độ và gói thêm lượt chấm AI (product.manage).
export function ProductsPage() {
  const products = useProducts()
  const levels = useLevelOptions()
  const [q, setQ] = useState('')
  const [status, setStatus] = useState('')
  const [editing, setEditing] = useState<Editing>(null)
  const [toggling, setToggling] = useState<AdminProduct | null>(null)
  const [bonusOf, setBonusOf] = useState<AdminProduct | null>(null)
  const [notice, setNotice] = useState('')
  const toggle = useCommerceWrite<AdminProduct>()

  const header = (
    <PageHeader
      title="Gói bán"
      subtitle="Giá và thời hạn của gói khóa học, gói thêm lượt chấm AI. Đổi giá không ảnh hưởng đơn đã tạo."
      actions={
        products.data &&
        levels.data && (
          <Button variant="primary" icon={staffIcon.plus} onClick={() => setEditing({})}>
            Tạo gói
          </Button>
        )
      }
    />
  )
  if (products.isPending || levels.isPending)
    return (
      <>
        {header}
        <Loading text="Đang tải gói bán…" />
      </>
    )
  if (products.isError || levels.isError) {
    const failed = products.isError ? products : levels
    return (
      <>
        {header}
        <RetryError error={failed.error} onRetry={() => failed.refetch()} title="Không thể tải gói bán" />
      </>
    )
  }

  const term = q.trim().toLocaleLowerCase('vi')
  const shown = products.data.filter((p) => (!status || p.status === status) && (!term || p.name.toLocaleLowerCase('vi').includes(term)))
  const byLevel = new Map(levels.data.map((l) => [l.levelId, l]))
  const levelOf = (p: AdminProduct) => byLevel.get(p.levelIds[0])
  const filtering = !!term || !!status

  const menu = (p: AdminProduct): RowMenuItem[] => [
    { label: 'Sửa', icon: staffIcon.edit, onSelect: () => setEditing({ product: p }) },
    ...(p.type === 'LEVEL' ? [{ label: 'Khóa mở kèm', icon: staffIcon.plus, onSelect: () => setBonusOf(p) }] : []),
    p.status === 'ACTIVE'
      ? { label: 'Ngừng bán', icon: staffIcon.unpublish, danger: true, onSelect: () => setToggling(p) }
      : { label: 'Mở bán lại', icon: staffIcon.check, onSelect: () => setToggling(p) },
  ]
  const nameCol: Column<AdminProduct> = {
    key: 'name',
    header: 'Tên gói',
    render: (p) => (
      <span className="flex min-w-0 flex-col leading-tight">
        <span className="font-bold text-ink">{p.name}</span>
        {p.inUse && <span className="text-xs text-ink-muted">Đã có người mua hoặc link dùng</span>}
      </span>
    ),
  }
  const priceCol: Column<AdminProduct> = { key: 'price', header: 'Giá (VND)', numeric: true, render: (p) => formatVnd(p.priceVnd) }
  const statusCol: Column<AdminProduct> = { key: 'status', header: 'Trạng thái', render: (p) => <ProductStatus p={p} /> }

  // Mỗi khóa một thẻ; cấp độ không có gói đang bán được nhắc ở cuối thẻ để không sót khi mở bán.
  const courses = [...new Map(levels.data.map((l) => [l.courseId, l])).values()]
  const levelProducts = shown.filter((p) => p.type === 'LEVEL')
  const orphan = levelProducts.filter((p) => !levelOf(p))
  const addons = shown.filter((p) => p.type === 'AI_ADDON')

  const courseCard = (c: LevelOption) => {
    const courseLevels = levels.data.filter((l) => l.courseId === c.courseId)
    const rows = levelProducts
      .filter((p) => levelOf(p)?.courseId === c.courseId)
      .sort((a, b) => courseLevels.findIndex((l) => l.levelId === a.levelIds[0]) - courseLevels.findIndex((l) => l.levelId === b.levelIds[0]) || (a.accessDays ?? 0) - (b.accessDays ?? 0))
    const unsold = courseLevels.filter((l) => !products.data.some((p) => p.status === 'ACTIVE' && p.levelIds.includes(l.levelId)))
    if (filtering && rows.length === 0) return null
    return (
      <Card
        key={c.courseId}
        flush
        title={
          <span className="flex flex-wrap items-center gap-x-3 gap-y-1">
            {c.courseTitle}
            {c.courseStatus !== 'PUBLISHED' && <Status tone="neutral">Khóa chưa xuất bản</Status>}
          </span>
        }
        action={
          <Button variant="ghost" icon={staffIcon.plus} onClick={() => setEditing({ type: 'LEVEL', levelId: (unsold[0] ?? courseLevels[0]).levelId })} aria-label={`Tạo gói cho khóa ${c.courseTitle}`}>
            Thêm gói
          </Button>
        }
      >
        <p className="border-b border-line px-4 py-2 text-xs text-ink-secondary">
          Mỗi gói tặng kèm <strong className="text-ink">{periodLabel(c)}</strong> chấm AI theo cài đặt của khóa ở CMS.
        </p>
        <DataTable
          bare
          caption={`Gói bán của khóa ${c.courseTitle}`}
          rows={rows}
          rowKey={(p) => p.id}
          empty={<p className="px-4 py-3 text-[13px] font-semibold text-ink-secondary">Khóa này chưa có gói bán nào.</p>}
          rowMenu={menu}
          rowMenuLabel={(p) => `Thao tác gói ${p.name}`}
          columns={[
            { key: 'level', header: 'Cấp độ', render: (p) => levelOf(p)?.levelTitle ?? '—' },
            nameCol,
            { key: 'days', header: 'Thời hạn', render: (p) => (p.accessDays ? formatDays(p.accessDays) : '—') },
            priceCol,
            statusCol,
          ]}
        />
        {!filtering && unsold.length > 0 && (
          <p className="border-t border-line px-4 py-2 text-xs text-ink-secondary">
            Cấp độ chưa có gói đang bán: {unsold.map((l) => l.levelTitle + (l.levelStatus !== 'PUBLISHED' ? ' (bản nháp)' : '')).join(', ')}.
          </p>
        )}
      </Card>
    )
  }

  const cards = courses.map(courseCard).filter(Boolean)
  const nothing = products.data.length === 0

  return (
    <>
      {header}
      {notice && (
        <p role="status" className="rounded-[8px] bg-success-bg px-3 py-2 text-[13px] font-bold text-success-fg">
          {notice}
        </p>
      )}
      {nothing ? (
        <Card>
          <div className="flex flex-col items-start gap-2">
            <h2 className="text-[15px] font-bold text-ink">Chưa có gói bán nào</h2>
            <p className="text-[13px] text-ink-secondary">
              {levels.data.length === 0 ? 'Tạo khóa học và cấp độ ở CMS trước, rồi quay lại đặt giá.' : 'Tạo gói đầu tiên để học viên mua được khóa học.'}
            </p>
            {levels.data.length > 0 && (
              <Button variant="primary" icon={staffIcon.plus} onClick={() => setEditing({})}>
                Tạo gói
              </Button>
            )}
          </div>
        </Card>
      ) : (
        <>
          <FilterBar>
            <SearchInput aria-label="Tìm theo tên gói" value={q} onChange={(e) => setQ(e.target.value)} placeholder="Tìm tên gói" className="w-full sm:w-[260px]" />
            <Select aria-label="Trạng thái bán" value={status} onChange={(e) => setStatus(e.target.value)} className="w-full sm:w-44">
              <option value="">Mọi trạng thái</option>
              <option value="ACTIVE">Đang bán</option>
              <option value="INACTIVE">Ngừng bán</option>
            </Select>
          </FilterBar>
          {filtering && shown.length === 0 && <p className="font-semibold text-ink-secondary">Không có gói nào khớp bộ lọc.</p>}
          {cards}
          {orphan.length > 0 && (
            <Card title="Gói khóa học khác" flush>
              <DataTable bare caption="Gói khóa học không còn cấp độ" rows={orphan} rowKey={(p) => p.id} rowMenu={menu} columns={[nameCol, priceCol, statusCol]} />
            </Card>
          )}
          {(!filtering || addons.length > 0) && (
            <Card
              title="Gói thêm lượt chấm AI"
              flush
              action={
                <Button variant="ghost" icon={staffIcon.plus} onClick={() => setEditing({ type: 'AI_ADDON' })} aria-label="Tạo gói thêm lượt chấm AI">
                  Thêm gói
                </Button>
              }
            >
              <p className="border-b border-line px-4 py-2 text-xs text-ink-secondary">Lượt mua thêm cộng dồn, không có thời hạn và dùng sau lượt định kỳ của khóa.</p>
              <DataTable
                bare
                caption="Gói thêm lượt chấm AI"
                rows={addons}
                rowKey={(p) => p.id}
                rowMenu={menu}
                rowMenuLabel={(p) => `Thao tác gói ${p.name}`}
                empty={<p className="px-4 py-3 text-[13px] font-semibold text-ink-secondary">Chưa có gói thêm lượt nào.</p>}
                columns={[nameCol, { key: 'quota', header: 'Số lượt', numeric: true, render: (p) => `${p.aiQuota ?? 0} lượt` }, priceCol, statusCol]}
              />
            </Card>
          )}
        </>
      )}

      {editing && (
        <ProductFormDialog
          product={editing.product}
          levels={levels.data}
          initialType={editing.type}
          initialLevelId={editing.levelId}
          onClose={() => setEditing(null)}
          onSaved={(p, created) => {
            setEditing(null)
            setNotice(created ? `Đã tạo gói "${p.name}".` : `Đã lưu gói "${p.name}".`)
          }}
        />
      )}
      {bonusOf && (
        <BonusDialog
          product={bonusOf}
          levels={levels.data}
          onClose={() => setBonusOf(null)}
          onSaved={(p) => {
            setBonusOf(null)
            setNotice(`Đã lưu khóa mở kèm của gói "${p.name}".`)
          }}
        />
      )}
      {toggling && (
        <ReasonConfirmDialog
          title={toggling.status === 'ACTIVE' ? 'Ngừng bán gói này?' : 'Mở bán lại gói này?'}
          subtitle={toggling.name}
          danger={toggling.status === 'ACTIVE'}
          consequence={
            toggling.status === 'ACTIVE'
              ? 'Học viên sẽ không mua được gói này nữa. Người đã mua vẫn giữ quyền học, link kích hoạt đã tạo vẫn dùng được đến khi hết hạn hoặc bị thu hồi.'
              : 'Học viên mua được gói này trở lại.'
          }
          confirmLabel={toggling.status === 'ACTIVE' ? 'Ngừng bán' : 'Mở bán lại'}
          busy={toggle.isPending}
          error={toggle.error}
          onClose={() => {
            toggle.reset()
            setToggling(null)
          }}
          onConfirm={(reason) =>
            toggle.mutate(() => commerceWrites.patchProduct(toggling.id, { status: toggling.status === 'ACTIVE' ? 'INACTIVE' : 'ACTIVE' }, reason), {
              onSuccess: (p) => {
                setToggling(null)
                setNotice(p.status === 'ACTIVE' ? `Đã mở bán lại gói "${p.name}".` : `Đã ngừng bán gói "${p.name}".`)
              },
            })
          }
        />
      )}
    </>
  )
}
