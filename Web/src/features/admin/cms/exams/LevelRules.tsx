import { useState } from 'react'
import { Button, IconButton, Select, staffIcon } from '../../../../components/staff'
import { levelLabel } from '../../../placement/labels'
import { CEFR_LEVELS, type Level } from '../../../placement/types'
import { Loading, RetryError } from '../../ui'
import { Block, labelCls } from '../staffForm'
import { examApi, SKILL_LABEL, useExamWrite, useLevelRules, type LevelRule } from './api'
import { validateLevelRules, type LevelRow } from './rules'
import { ErrorText, Field } from './ui'

const toRow = (r: LevelRule): LevelRow => ({ ...r, minPercent: String(r.minPercent) })

function Editor({ bankId, skills, initial }: { bankId: number; skills: string[]; initial: LevelRule[] }) {
  const [rows, setRows] = useState(initial.map(toRow))
  const [error, setError] = useState('')
  const save = useExamWrite((rules: LevelRule[]) => examApi.putLevelRules(bankId, rules))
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
      {flat.length === 0 && <p className="text-[13px] text-ink-secondary">Chưa có bảng: học viên chỉ thấy số câu đúng.</p>}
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
      {q.isPending ? <Loading /> : q.isError ? <RetryError error={q.error} onRetry={() => q.refetch()} /> : <Editor key={bankId} bankId={bankId} skills={skills} initial={q.data} />}
    </Block>
  )
}
