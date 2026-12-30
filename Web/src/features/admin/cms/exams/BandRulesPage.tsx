import { useState, type FormEvent } from 'react'
import { Button, Card, DataTable, PageHeader, Select, staffIcon } from '../../../../components/staff'
import { Loading, RetryError } from '../../ui'
import { labelCls } from '../staffForm'
import { examApi, SKILL_LABEL, SKILLS, useBandRules, useExamWrite, usePlacementConfig, type BandRule } from './api'
import { validateRules, type RuleRow } from './rules'
import { ErrorText, Field } from './ui'
import { LevelCourses } from './LevelCourses'
import { CefrRules } from './LevelRules'
import { IeltsCourses } from './IeltsCourses'

const toRow = (r: BandRule): RuleRow => ({ skill: r.skill, minPercent: String(r.minPercent), band: String(r.band) })

function RulesEditor({ initial }: { initial: BandRule[] }) {
  const [rows, setRows] = useState<RuleRow[]>(initial.map(toRow))
  const [draft, setDraft] = useState<RuleRow>({ skill: SKILLS[0], minPercent: '', band: '' })
  const [errors, setErrors] = useState<string[]>([])
  const save = useExamWrite(examApi.putRules)

  const add = (e: FormEvent) => {
    e.preventDefault()
    const next = [...rows, draft]
    const { errors: errs } = validateRules(next)
    setErrors(errs)
    if (errs.length) return
    setRows(next)
    setDraft({ ...draft, minPercent: '', band: '' })
  }
  const submit = () => {
    const { rules, errors: errs } = validateRules(rows)
    setErrors(errs)
    if (!errs.length) save.mutate(rules)
  }

  return (
    <>
      <Card
        title="Các mốc quy đổi IELTS"
        action={
          <Button variant="primary" onClick={submit} disabled={save.isPending}>
            Lưu bảng quy đổi
          </Button>
        }
      >
        <p className="mb-3 text-[13px] text-ink-secondary">Mỗi kỹ năng: đạt từ mốc % câu đúng trở lên thì được band tương ứng. Áp dụng cho đề không có bảng riêng.</p>
        <DataTable
          caption="Các mốc quy đổi IELTS"
          rows={rows.map((r, i) => ({ r, i }))}
          rowKey={({ r, i }) => `${r.skill}-${r.minPercent}-${i}`}
          rowMenuLabel={({ r }) => `Thao tác mốc ${SKILL_LABEL[r.skill] ?? r.skill} ${r.minPercent}%`}
          empty={<p className="text-[13px] text-ink-secondary">Chưa có mốc nào.</p>}
          columns={[
            { key: 'skill', header: 'Kỹ năng', render: ({ r }) => <strong>{SKILL_LABEL[r.skill] ?? r.skill}</strong> },
            { key: 'min', header: 'Mốc', render: ({ r }) => `Từ ${r.minPercent}% đúng` },
            { key: 'band', header: 'Band', numeric: true, render: ({ r }) => `Band ${r.band}` },
          ]}
          rowMenu={({ i }) => [{ label: 'Xóa', icon: staffIcon.delete, danger: true, onSelect: () => setRows(rows.filter((_, j) => j !== i)) }]}
        />
      </Card>
      <Card title="Thêm mốc">
        <form onSubmit={add} className="flex flex-col gap-3 md:flex-row md:items-end">
          <label className="flex min-w-0 flex-1 flex-col gap-1.5">
            <span className={labelCls}>Kỹ năng</span>
            <Select value={draft.skill} onChange={(e) => setDraft({ ...draft, skill: e.target.value })}>
              {SKILLS.map((s) => (
                <option key={s} value={s}>
                  {SKILL_LABEL[s]}
                </option>
              ))}
            </Select>
          </label>
          <Field label="Từ % câu đúng" type="number" min={0} max={100} step={1} value={draft.minPercent} onChange={(e) => setDraft({ ...draft, minPercent: e.target.value })} />
          <Field label="Band" type="number" min={0} max={9} step={0.5} value={draft.band} onChange={(e) => setDraft({ ...draft, band: e.target.value })} />
          <Button type="submit" icon={staffIcon.plus}>
            Thêm mốc
          </Button>
        </form>
      </Card>
      {errors.length > 0 && (
        <ul role="alert" className="font-bold text-danger-fg">
          {errors.map((m) => (
            <li key={m}>{m}</li>
          ))}
        </ul>
      )}
      <ErrorText error={save.error} />
      {save.isSuccess && <p role="status" className="font-bold text-brand-strong">Đã lưu bảng quy đổi.</p>}
    </>
  )
}

function RetakeConfig({ initial }: { initial: number | null }) {
  const [value, setValue] = useState(initial === null ? '' : String(initial))
  const save = useExamWrite(examApi.putConfig)
  const n = Number(value)
  const valid = value === '' || (Number.isInteger(n) && n >= 0 && n <= 100)
  return (
    <Card title="Số lần làm lại đề đầu vào" action={<Button variant="primary" disabled={!valid || save.isPending} onClick={() => save.mutate(value === '' ? null : n)}>Lưu cấu hình</Button>}>
      <div className="flex flex-col gap-3">
      <Field
        label="Số lần làm lại tối đa"
        type="number"
        min={0}
        max={100}
        value={value}
        onChange={(e) => setValue(e.target.value)}
        hint="Để trống = không cho làm lại."
      />
      <ErrorText error={save.error} />
      {save.isSuccess && <p role="status" className="font-bold text-brand-strong">Đã lưu cấu hình.</p>}
      </div>
    </Card>
  )
}

// FR-ADM-06, FR-EXAM-03 (Figma 482:17234): bảng quy đổi điểm và cấu hình đề đầu vào.
// Quy đổi band đề thi khóa (D-12) nằm ở màn soạn đề (BankBandRules).
export function BandRulesPage() {
  const rules = useBandRules()
  const config = usePlacementConfig()
  return (
    <div className="flex flex-col gap-4">
      <PageHeader
        breadcrumb={[{ label: 'Đề thi', to: '/quan-tri/cms/de-thi' }, { label: 'Quy đổi điểm' }]}
        title="Bảng quy đổi điểm"
        subtitle="Ánh xạ kết quả sang thang điểm của đề đầu vào."
      />
      <section aria-labelledby="ielts-rules" className="flex flex-col gap-4">
        <h2 id="ielts-rules" className="text-[18px] font-extrabold text-ink">Đề IELTS</h2>
        {rules.isPending ? <Loading /> : rules.isError ? <RetryError error={rules.error} onRetry={() => rules.refetch()} /> : <RulesEditor initial={rules.data} />}
        <IeltsCourses />
      </section>
      <section aria-labelledby="cefr-rules" className="flex flex-col gap-4">
        <h2 id="cefr-rules" className="text-[18px] font-extrabold text-ink">Đề CEFR</h2>
        <CefrRules />
        <LevelCourses />
      </section>
      {config.isPending ? <Loading /> : config.isError ? <RetryError error={config.error} onRetry={() => config.refetch()} /> : <RetakeConfig initial={config.data.maxRetakes} />}
    </div>
  )
}
