import { useId, useState } from 'react'
import { useForm } from 'react-hook-form'
import { applyApiError } from '../../../auth/formErrors'
import { ApiError } from '../../../lib/api'
import { Button, Select } from '../../../components/staff'
import { FieldText } from '../ui'
import { staffLabelCls, writeMessage } from './ui'

export interface FieldDef {
  name: string
  label: string
  kind?: 'text' | 'number' | 'select' | 'check'
  options?: readonly (string | readonly [string, string])[]
  required?: boolean
  half?: boolean
  hint?: string
}
type Values = Record<string, string | boolean>

// Giá trị form -> body JSON: ô trống thì bỏ, số đổi sang number.
export function toBody(fields: FieldDef[], v: Values) {
  const body: Record<string, unknown> = {}
  for (const f of fields) {
    const x = v[f.name]
    if (f.kind === 'check') body[f.name] = !!x
    else if (typeof x === 'string' && x.trim() !== '') body[f.name] = f.kind === 'number' ? Number(x) : x.trim()
  }
  return body
}

interface Props {
  fields: FieldDef[]
  initial?: Values
  submitLabel: string
  onSubmit: (body: Record<string, unknown>) => Promise<unknown>
  onCancel?: () => void
}

// Form nhỏ dùng chung cho cấp độ, chủ đề, bài giảng; lỗi 400/409 của máy chủ hiện tại ô hoặc dưới form.
export function NodeForm({ fields, initial, submitLabel, onSubmit, onCancel }: Props) {
  const uid = useId()
  const [formError, setFormError] = useState('')
  const [saved, setSaved] = useState(false)
  const form = useForm<Values>({ defaultValues: initial ?? {} })
  const { errors } = form.formState
  const submit = form.handleSubmit(async (v) => {
    setFormError('')
    setSaved(false)
    try {
      await onSubmit(toBody(fields, v))
      if (!initial) form.reset()
      else setSaved(true)
    } catch (e) {
      const own = e instanceof ApiError && e.status !== 401 && e.status !== 403 && e.status < 500
      setFormError(own ? applyApiError(e, form.setError, fields.map((f) => f.name)) : writeMessage(e))
    }
  })
  return (
    <form onSubmit={submit} noValidate className="flex flex-col gap-3">
      <div className="grid gap-3 sm:grid-cols-2">
        {fields.map((f) => {
          const id = `${uid}-${f.name}`
          const span = f.half ? '' : 'sm:col-span-2'
          const rules = {
            required: f.required ? `Vui lòng nhập ${f.label.toLowerCase()}` : false,
            // Số nguyên dương: chặn "abc" thay vì gửi NaN/null.
            validate: f.kind === 'number' ? (x: unknown) => !String(x ?? '').trim() || /^[1-9]\d*$/.test(String(x).trim()) || `${f.label} phải là số nguyên từ 1` : undefined,
          }
          if (f.kind === 'check')
            return (
              <label key={f.name} className={`flex min-h-11 items-center gap-2 text-[13px] font-bold text-ink md:min-h-9 ${span}`}>
                <input type="checkbox" {...form.register(f.name)} className="size-5" />
                {f.label}
              </label>
            )
          if (f.kind === 'select')
            return (
              <div key={f.name} className={`flex flex-col gap-1.5 ${span}`}>
                <label htmlFor={id} className={staffLabelCls}>
                  {f.label}
                </label>
                <Select id={id} aria-describedby={f.hint ? `${id}-hint` : undefined} {...form.register(f.name)}>
                  {!f.required && <option value="">Không chọn</option>}
                  {f.options?.map((o) => {
                    const [val, text] = typeof o === 'string' ? [o, o] : o
                    return (
                      <option key={val} value={val}>
                        {text}
                      </option>
                    )
                  })}
                </Select>
                {f.hint && (
                  <p id={`${id}-hint`} className="text-xs text-ink-secondary">
                    {f.hint}
                  </p>
                )}
              </div>
            )
          return (
            <div key={f.name} className={span}>
              <FieldText
                id={id}
                label={f.label}
                reg={form.register(f.name, rules)}
                error={errors[f.name] as never}
              />
            </div>
          )
        })}
      </div>
      {formError && (
        <p role="alert" className="font-bold text-danger-fg">
          {formError}
        </p>
      )}
      {saved && (
        <p role="status" className="font-bold text-success-fg">
          Đã lưu.
        </p>
      )}
      <div className="flex flex-wrap gap-2">
        <Button type="submit" variant="primary" disabled={form.formState.isSubmitting}>
          {submitLabel}
        </Button>
        {onCancel && <Button onClick={onCancel}>Hủy</Button>}
      </div>
    </form>
  )
}
