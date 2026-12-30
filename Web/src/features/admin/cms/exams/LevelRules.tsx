import { useState } from 'react'
import { Link } from 'react-router'
import { Button, IconButton, Select, staffIcon } from '../../../../components/staff'
import { levelLabel } from '../../../placement/labels'
import { CEFR_LEVELS, type Level } from '../../../placement/types'
import { Loading, RetryError } from '../../ui'
import { Block, labelCls } from '../staffForm'
import { BANK_SKILLS, examApi, SKILL_LABEL, useCefrRules, useExamWrite, useLevelRules, type LevelRule } from './api'
import { validateLevelRules, type LevelRow } from './rules'
import { ErrorText, Field } from './ui'

const toRow = (r: LevelRule): LevelRow => ({ ...r, minPercent: String(r.minPercent) })

interface EditorProps {
  skills: readonly string[]
  initial: LevelRule[]
  empty: string
  put: (rules: LevelRule[]) => Promise<LevelRule[]>
}

function Editor({ skills, initial, empty, put }: EditorProps) {
  const [rows, setRows] = useState(initial.map(toRow))
  const [error, setError] = useState('')
  const save = useExamWrite(put)
  const flat = skills.flatMap((skill) => rows.filter((r) => r.skill === skill))
  const edit = (next: LevelRow[]) => {
    save.reset()
    setError('')
    setRows(next)
  }
  const patch = (row: LevelRow, change: Partial<LevelRow>) => edit(rows.map((r) => r === row ? { ...r, ...change } : r))
  const submit = () => {
    const { rules, error: problem } = validateLevelRules(flat)
    setError(problem)
    if (!problem) save.mutate(rules, { onSuccess: (saved) => setRows(saved.map(toRow)) })
  }

  return (
    <fieldset disabled={save.isPending} className="flex min-w-0 flex-col gap-3">
      {flat.length === 0 && <p className="text-[13px] text-ink-secondary">{empty}</p>}
      {skills.map((skill) => {
        const label = SKILL_LABEL[skill] ?? skill
        return (
          <div key={skill} className="flex flex-col gap-2">
            <h3 className={labelCls}>{label}</h3>
            {flat.filter((r) => r.skill === skill).map((r, i) => (
              <div key={i} className="flex max-w-lg flex-wrap items-end gap-2">
                <Field label="Đúng từ %" aria-label={`${label} dòng ${i + 1} đúng từ %`} type="number" min={0} max={100} step={1} value={r.minPercent} onChange={(e) => patch(r, { minPercent: e.target.value })} />
                <label className="flex min-w-28 flex-1 flex-col gap-1.5">
                  <span className={labelCls}>Trình độ</span>
                  <Select aria-label={`${label} dòng ${i + 1} trình độ`} value={r.level} onChange={(e) => patch(r, { level: e.target.value as Level | '' })}>
                    <option value="">Chọn trình độ</option>
                    {CEFR_LEVELS.map((level) => <option key={level} value={level}>{levelLabel(level)}</option>)}
                  </Select>
                </label>
                <IconButton icon={staffIcon.delete} aria-label={`Xóa dòng ${i + 1} ${label}`} onClick={() => edit(rows.filter((x) => x !== r))} />
              </div>
            ))}
            <Button icon={staffIcon.plus} onClick={() => edit([...rows, { skill, minPercent: '', level: '' }])} className="self-start">Thêm mốc {label}</Button>
          </div>
        )
      })}
      {error && <p role="alert" className="font-bold text-danger-fg">{error}</p>}
      <ErrorText error={save.error} />
      {save.isSuccess && <p role="status" className="font-bold text-brand-strong">Đã lưu bảng quy đổi.</p>}
      <Button variant="primary" onClick={submit} disabled={save.isPending} className="self-start">Lưu bảng quy đổi</Button>
    </fieldset>
  )
}

export function LevelRules({ bankId, skills }: { bankId: number; skills: string[] }) {
  const q = useLevelRules(bankId)
  return (
    <Block title="Bảng quy đổi trình độ">
      <p className="text-[13px] text-ink-secondary">
        Kỹ năng để trống thì dùng <Link to="/quan-tri/cms/de-thi/quy-doi" className="font-bold text-brand-strong hover:underline">bảng chung</Link>.
      </p>
      {q.isPending ? <Loading /> : q.isError ? <RetryError error={q.error} onRetry={() => q.refetch()} />
        : <Editor key={bankId} skills={skills} initial={q.data} empty="Đề chưa có bảng riêng." put={(rules) => examApi.putLevelRules(bankId, rules)} />}
    </Block>
  )
}

export function CefrRules() {
  const q = useCefrRules()
  return (
    <Block title="Bảng quy đổi trình độ chung">
      <p className="text-[13px] text-ink-secondary">Đạt từ mốc % trở lên thì được trình độ tương ứng. Áp dụng cho kỹ năng đề không đặt bảng riêng.</p>
      {q.isPending ? <Loading /> : q.isError ? <RetryError error={q.error} onRetry={() => q.refetch()} />
        : <Editor skills={BANK_SKILLS} initial={q.data} empty="Chưa có mốc nào: kết quả chỉ có %, chưa có trình độ." put={examApi.putCefrRules} />}
    </Block>
  )
}
