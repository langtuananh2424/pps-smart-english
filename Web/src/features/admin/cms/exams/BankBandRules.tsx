import type { UseMutationResult } from '@tanstack/react-query'
import { useState } from 'react'
import { Link } from 'react-router'
import { Loading, RetryError } from '../../ui'
import { Button, IconButton, staffIcon } from '../../../../components/staff'
import { Block, inputCls } from '../staffForm'
import { detailsOf } from '../questions/util'
import { BANK_SKILLS, examApi, SKILL_LABEL, SKILLS, useBankBandRules, useExamWrite, usePlacementBankRules, type BandRule } from './api'
import { ErrorText } from './ui'

interface Row {
  skill: string
  minPercent: string
  band: string
}
const toRow = (r: BandRule): Row => ({ ...r, minPercent: String(r.minPercent), band: String(r.band) })

// Lỗi 400: khóa "rules[i].trường" gắn vào dòng i của danh sách phẳng; lỗi trùng ("... <kỹ năng> <mốc %>") gắn vào dòng trùng đầu tiên.
function errorsByRow(error: unknown, flat: Row[]): { byRow: Map<number, string[]>; general: string[] } {
  const byRow = new Map<number, string[]>()
  const general: string[] = []
  for (const [k, v] of Object.entries(detailsOf(error))) {
    const msg = String(v)
    const idx = /^rules\[(\d+)\]/.exec(k)
    const dup = /(\w+) (\d+)$/.exec(msg)
    const at = idx ? Number(idx[1]) : dup ? flat.findIndex((r) => r.skill === dup[1] && r.minPercent === dup[2]) : -1
    if (at >= 0) byRow.set(at, [...(byRow.get(at) ?? []), msg])
    else general.push(msg)
  }
  return { byRow, general }
}

const Alert = ({ text }: { text: string }) => (
  <p role="alert" className="font-bold text-danger-fg">
    {text}
  </p>
)

interface EditorProps {
  skills: readonly string[]
  initial: BandRule[]
  save: UseMutationResult<BandRule[], Error, BandRule[]>
}

function Editor({ skills, initial, save }: EditorProps) {
  const [rows, setRows] = useState<Row[]>(initial.map(toRow))
  const [clientErr, setClientErr] = useState('')
  // Thứ tự gửi = nhóm theo kỹ năng; chỉ số lỗi của BE khớp thứ tự này.
  const flat = skills.flatMap((s) => rows.filter((r) => r.skill === s))
  const { byRow, general } = errorsByRow(save.error, flat)
  const hasDetails = Object.keys(detailsOf(save.error)).length > 0
  // Mọi thay đổi bảng làm chỉ số lỗi cũ lệch dòng, nên xóa lỗi đã nhận.
  const edit = (next: Row[]) => {
    save.reset()
    setRows(next)
  }
  const patch = (r: Row, p: Partial<Row>) => edit(rows.map((x) => (x === r ? { ...x, ...p } : x)))

  const submit = () => {
    const rules = flat.map((r) => ({ skill: r.skill, minPercent: Number(r.minPercent), band: Number(r.band.replace(',', '.')) }))
    if (flat.some((r, i) => r.minPercent.trim() === '' || r.band.trim() === '' || Number.isNaN(rules[i].minPercent) || Number.isNaN(rules[i].band))) {
      setClientErr('Mỗi dòng cần nhập % tối thiểu và band.')
      return
    }
    if (rules.some((r) => !Number.isInteger(r.minPercent) || r.minPercent < 0 || r.minPercent > 100)) {
      setClientErr('Mốc % là số nguyên từ 0 đến 100.')
      return
    }
    if (rules.some((r) => r.band < 0 || r.band > 9 || (r.band * 2) % 1 !== 0)) {
      setClientErr('Band từ 0 đến 9, bước 0,5.')
      return
    }
    if (rules.some((r, i) => rules.findIndex((x) => x.skill === r.skill && x.minPercent === r.minPercent) !== i)) {
      setClientErr('Mỗi kỹ năng không được có hai dòng cùng mốc %.')
      return
    }
    setClientErr('')
    save.mutate(rules)
  }

  return (
    <>
      {skills.map((s) => (
        <div key={s} className="flex flex-col gap-2">
          <h3 className="text-[13px] font-extrabold text-ink">{SKILL_LABEL[s]}</h3>
          {flat.map((r, i) => {
            if (r.skill !== s) return null
            const n = flat.slice(0, i).filter((x) => x.skill === s).length + 1
            return (
              <div key={`${s}-${i}`} className="flex flex-col gap-1">
                <div className="flex flex-wrap items-center gap-2">
                  <label className="flex items-center gap-2 text-[13px] text-ink-secondary">
                    Từ %
                    <input type="number" min={0} max={100} step={1} value={r.minPercent} onChange={(e) => patch(r, { minPercent: e.target.value })} aria-label={`${SKILL_LABEL[s]} dòng ${n} từ %`} className={`${inputCls} w-28`} />
                  </label>
                  <label className="flex items-center gap-2 text-[13px] text-ink-secondary">
                    Band
                    <input type="number" min={0} max={9} step={0.5} value={r.band} onChange={(e) => patch(r, { band: e.target.value })} aria-label={`${SKILL_LABEL[s]} dòng ${n} band`} className={`${inputCls} w-24`} />
                  </label>
                  <IconButton icon={staffIcon.delete} onClick={() => edit(rows.filter((x) => x !== r))} aria-label={`Xóa dòng ${n} ${SKILL_LABEL[s]}`} />
                </div>
                {byRow.get(i)?.map((m) => <Alert key={m} text={m} />)}
              </div>
            )
          })}
          <Button icon={staffIcon.plus} onClick={() => edit([...rows, { skill: s, minPercent: '', band: '' }])} className="self-start">
            Thêm mốc {SKILL_LABEL[s]}
          </Button>
        </div>
      ))}
      {clientErr && <Alert text={clientErr} />}
      {general.map((m) => <Alert key={m} text={m} />)}
      {/* Lỗi có chi tiết đã hiện ở dòng; ErrorText chỉ cho lỗi không có chi tiết (403, mạng). */}
      {!hasDetails && <ErrorText error={save.error} />}
      {save.isSuccess && (
        <p role="status" className="text-[13px] font-bold text-brand-strong">
          Đã lưu bảng quy đổi.
        </p>
      )}
      <Button variant="primary" onClick={submit} disabled={save.isPending} className="self-start">
        Lưu bảng quy đổi
      </Button>
    </>
  )
}

// FR-EXAM-03, FR-ADM-06, D-12, D-167, D-267 (Figma "CMS đề thi · Quy đổi điểm"): mỗi kỹ năng một bảng "% điểm tối thiểu -> band". Bảng rỗng = xóa bảng.
export function BankBandRules({ bankId, placement = false }: { bankId: number; placement?: boolean }) {
  const course = useBankBandRules(bankId, !placement)
  const own = usePlacementBankRules(bankId, placement)
  const q = placement ? own : course
  // Đặt ngoài Editor: tải lại dữ liệu làm Editor dựng lại, thông báo đã lưu phải còn.
  const save = useExamWrite((rules: BandRule[]) => (placement ? examApi.putPlacementBankRules : examApi.putBankRules)(bankId, rules))
  return (
    <Block title="Bảng quy đổi band của đề">
      {placement && (
        <p className="text-[13px] text-ink-secondary">
          Kỹ năng để trống dùng{' '}
          <Link to="/quan-tri/cms/de-thi/quy-doi" className="font-bold text-brand-strong hover:underline">
            bảng chung
          </Link>.
        </p>
      )}
      {q.isPending ? <Loading /> : q.isError ? <RetryError error={q.error} onRetry={() => q.refetch()} /> : <Editor key={JSON.stringify(q.data)} skills={placement ? SKILLS : BANK_SKILLS} initial={q.data} save={save} />}
    </Block>
  )
}
