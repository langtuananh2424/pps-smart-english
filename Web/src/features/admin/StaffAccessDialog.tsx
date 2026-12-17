import { zodResolver } from '@hookform/resolvers/zod'
import { useState, type ReactNode } from 'react'
import { useForm } from 'react-hook-form'
import { useAuth } from '../../auth/AuthContext'
import { Button, Field, Select, Status } from '../../components/staff'
import type { Account } from './accountsApi'
import { AdminDialog, confirmDiscard } from './AdminDialog'
import { rbacWrites, usePermissionCatalog, useRbacWrite, useRoles, useUserAccess, type Override } from './api'
import { EFFECT, OverrideList } from './overrides'
import { PermissionList } from './PermissionList'
import { labelCls, TextField } from './staffFields'
import { isLastAdmin, LastAdminBlock, Loading, reasonSchema, RetryError, WriteError } from './ui'

// Hết hạn cuối ngày theo giờ máy người dùng.
const endOfDay = (date: string) => (date ? new Date(`${date}T23:59:59`).toISOString() : null)

const Group = ({ title, hint, children }: { title: string; hint: string; children: ReactNode }) => (
  <section className="flex flex-col gap-3 rounded-[12px] border border-line p-4">
    <div>
      <h3 className="text-[15px] font-bold text-ink">{title}</h3>
      <p className="text-[13px] text-ink-secondary">{hint}</p>
    </div>
    {children}
  </section>
)

const NOTHING = { role: '', permission: '', effect: 'GRANT' as Override['effect'], date: '' }

// FR-ADM-04: gán, gỡ vai trò và quyền riêng của một nhân sự. Mỗi nút lưu ngay một thay đổi, dùng lý do ở đầu hộp thoại.
export function StaffAccessDialog({ staff, onClose }: { staff: Pick<Account, 'id' | 'username' | 'displayName'>; onClose: () => void }) {
  const access = useUserAccess(String(staff.id))
  const roles = useRoles()
  const catalog = usePermissionCatalog()
  const write = useRbacWrite()
  const form = useForm({ resolver: zodResolver(reasonSchema), defaultValues: { reason: '' } })
  const [pick, setPick] = useState(NOTHING)
  const set = (patch: Partial<typeof NOTHING>) => setPick((p) => ({ ...p, ...patch }))
  const busy = write.isPending

  // Mọi thao tác đều qua kiểm tra lý do bắt buộc trước khi gửi. Xóa phần đã chọn của đúng thao tác vừa lưu.
  const act = (call: (reason: string) => Promise<unknown>, done: Partial<typeof NOTHING> = {}) => () =>
    void form.handleSubmit(({ reason }) =>
      write.mutate(
        { reason, call },
        {
          onSuccess: () => {
            form.reset()
            set(done)
          },
        },
      ),
    )()

  const userId = staff.id
  const roleName = (code: string) => roles.data?.find((r) => r.code === code)?.name ?? code
  // Không cho tự gỡ vai trò mang quyền quản lý phân quyền của chính mình; máy chủ cũng chặn (self_lockout).
  const isSelf = useAuth().user?.id === userId
  const keepsRbac = (code: string) => isSelf && !!roles.data?.find((r) => r.code === code)?.permissions.includes('rbac.manage')
  const dirty = form.formState.isDirty || !!pick.role || !!pick.permission
  const close = () => confirmDiscard(dirty) && onClose()

  return (
    <AdminDialog title={`Phân quyền “${staff.displayName || staff.username}”`} subtitle={`@${staff.username}`} busy={busy} onClose={close} large>
      {isLastAdmin(write.error) ? (
        <LastAdminBlock onBack={write.reset} />
      ) : access.isPending ? (
        <Loading />
      ) : access.isError ? (
        <RetryError error={access.error} onRetry={() => access.refetch()} />
      ) : (
        <>
          <div className="flex flex-col gap-1.5">
            <TextField id="reason" label="Lý do · Bắt buộc" reg={form.register('reason')} error={form.formState.errors.reason} placeholder="Nhập lý do thay đổi" />
            <p className="text-[13px] text-ink-secondary">Nhập lý do trước, rồi bấm nút bên dưới. Mỗi lần bấm lưu ngay một thay đổi và ghi vào nhật ký.</p>
          </div>
          <span role="status">{write.isSuccess && <Status tone="success">Đã lưu quyền.</Status>}</span>
          {write.isError && <WriteError error={write.error} />}

          <div className="grid items-start gap-4 md:grid-cols-2">
            <Group title="Vai trò" hint="Người này có mọi quyền của các vai trò được gán.">
              {access.data.roles.length === 0 ? (
                <p className="text-[14px] text-ink-secondary">Chưa có vai trò nào.</p>
              ) : (
                <ul className="divide-y divide-line rounded-[12px] border border-line">
                  {access.data.roles.map((code) => (
                    <li key={code} className="flex min-h-12 items-center justify-between gap-3 px-3 py-1.5">
                      <span className="text-[14px] font-bold text-ink">{roleName(code)}</span>
                      {keepsRbac(code) ? (
                        <span className="text-[13px] text-ink-secondary">Không tự gỡ được</span>
                      ) : (
                        <Button variant="danger" disabled={busy} onClick={act((r) => rbacWrites.removeRole(userId, code, r))} aria-label={`Gỡ vai trò ${roleName(code)}`}>
                          Gỡ
                        </Button>
                      )}
                    </li>
                  ))}
                </ul>
              )}
              <div className="flex items-end gap-2">
                <div className="flex min-w-0 flex-1 flex-col gap-1.5">
                  <label htmlFor="assign-role" className={labelCls}>
                    Gán thêm vai trò
                  </label>
                  <Select id="assign-role" value={pick.role} onChange={(e) => set({ role: e.target.value })}>
                    <option value="">Chọn vai trò</option>
                    {roles.data
                      ?.filter((r) => !access.data.roles.includes(r.code))
                      .map((r) => (
                        <option key={r.id} value={r.code}>
                          {r.name}
                        </option>
                      ))}
                  </Select>
                </div>
                <Button variant="primary" disabled={!pick.role || busy} onClick={act((r) => rbacWrites.assignRole(userId, pick.role, r), { role: '' })} aria-label="Gán vai trò">
                  Gán
                </Button>
              </div>
            </Group>

            <Group title="Quyền riêng" hint="Cho thêm hoặc chặn một quyền, chỉ với người này.">
              <OverrideList
                items={access.data.overrides}
                action={(o, label) => (
                  <Button variant="danger" disabled={busy} onClick={act((r) => rbacWrites.removeOverride(userId, o.permission, r))} aria-label={`Gỡ quyền riêng ${label}`}>
                    Gỡ
                  </Button>
                )}
              />
              <div className="flex flex-col gap-1.5">
                <label htmlFor="ov-permission" className={labelCls}>
                  Quyền
                </label>
                <Select id="ov-permission" value={pick.permission} onChange={(e) => set({ permission: e.target.value })}>
                  <option value="">Chọn quyền</option>
                  {catalog.data?.map((p) => (
                    <option key={p.code} value={p.code}>
                      {p.description}
                    </option>
                  ))}
                </Select>
              </div>
              <div className="grid gap-3 sm:grid-cols-2">
                <div className="flex flex-col gap-1.5">
                  <label htmlFor="ov-effect" className={labelCls}>
                    Kiểu
                  </label>
                  <Select id="ov-effect" value={pick.effect} onChange={(e) => set({ effect: e.target.value as Override['effect'] })}>
                    <option value="GRANT">{EFFECT.GRANT}</option>
                    <option value="REVOKE">{EFFECT.REVOKE}</option>
                  </Select>
                </div>
                <div className="flex flex-col gap-1.5">
                  <label htmlFor="ov-date" className={labelCls}>
                    Ngày hết hạn (tùy chọn)
                  </label>
                  <Field id="ov-date" type="date" value={pick.date} onChange={(e) => set({ date: e.target.value })} />
                </div>
              </div>
              <Button
                variant="primary"
                className="self-end"
                disabled={!pick.permission || busy}
                onClick={act((r) => rbacWrites.setOverride(userId, pick.permission, pick.effect, endOfDay(pick.date), r), { ...NOTHING, role: pick.role })}
              >
                Thêm quyền riêng
              </Button>
            </Group>
          </div>

          <details>
            <summary className="min-h-11 cursor-pointer py-2 text-[14px] font-bold text-brand-strong md:min-h-0">Xem quyền đang có ({access.data.effective.length})</summary>
            <PermissionList codes={access.data.effective} empty="Người này chưa có quyền nào." />
          </details>
        </>
      )}
      <div className="flex justify-end">
        <Button onClick={close} disabled={busy}>
          Đóng
        </Button>
      </div>
    </AdminDialog>
  )
}
