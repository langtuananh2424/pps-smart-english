import { zodResolver } from '@hookform/resolvers/zod'
import { useState, type SyntheticEvent } from 'react'
import { createPortal } from 'react-dom'
import { FormProvider, useForm } from 'react-hook-form'
import { AuthHeading, AuthShell, cardClass, primaryBtn, ServerError } from './AuthShell'
import { checkConsent, consentApiError, ConsentFields, consentPayload, consentSchema, type ConsentValues } from './consent'

const schema = consentSchema.superRefine(checkConsent)

// Bước "Bổ sung thông tin" cho tài khoản Google mới. Portal ra body vì GoogleSection nằm trong <form> khác.
export function GoogleConsentStep({ onSubmit, onCancel }: { onSubmit: (c: ReturnType<typeof consentPayload>) => Promise<void>; onCancel: () => void }) {
  const form = useForm<ConsentValues>({ resolver: zodResolver(schema), defaultValues: { dateOfBirth: '', termsAccepted: false, guardianConsent: false } })
  const [serverError, setServerError] = useState('')
  const submit = form.handleSubmit(async (v) => {
    setServerError('')
    try {
      await onSubmit(consentPayload(v))
    } catch (e) {
      setServerError(consentApiError(e, form.setError, v.dateOfBirth))
    }
  })
  const onFormSubmit = (e: SyntheticEvent) => {
    e.stopPropagation() // submit nổi qua portal lên form đăng ký
    return submit(e)
  }
  return createPortal(
    <div className="fixed inset-0 z-50 overflow-y-auto bg-page" role="dialog" aria-modal="true" aria-labelledby="google-consent-title">
      <AuthShell>
        <FormProvider {...form}>
          <form onSubmit={onFormSubmit} noValidate className={cardClass}>
            <div id="google-consent-title">
              <AuthHeading title="Bổ sung thông tin">Hoàn thành vài bước để kích hoạt tài khoản bằng Google.</AuthHeading>
            </div>
            <ConsentFields idPrefix="g-" />
            <ServerError text={serverError} />
            <button type="submit" disabled={form.formState.isSubmitting} className={primaryBtn}>
              {form.formState.isSubmitting ? 'Đang hoàn tất...' : 'Hoàn tất đăng ký'}
            </button>
            <button type="button" onClick={onCancel} className="min-h-11 text-[15px] font-black text-brand-strong">Quay lại</button>
          </form>
        </FormProvider>
      </AuthShell>
    </div>,
    document.body,
  )
}
