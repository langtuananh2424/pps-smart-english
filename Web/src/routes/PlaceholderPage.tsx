import { Link, useNavigate } from 'react-router'
import { CamMascot } from '../features/gamification/cam/CamMascot'
import { pillNeutral, pillPrimary } from '../features/practice/questions/ui'

export function PlaceholderPage({ title }: { title: string }) {
  const navigate = useNavigate()
  return (
    <section className="mx-auto flex max-w-lg flex-col items-center rounded-lg border-[1.5px] border-line bg-surface p-8 text-center">
      <CamMascot mood="idle" />
      <h1 className="mt-4 text-2xl font-black text-ink">{title}</h1>
      <p className="mt-2 font-semibold text-ink-secondary">Tính năng này đang được hoàn thiện và sẽ sớm ra mắt.</p>
      <div className="mt-6 flex flex-wrap justify-center gap-3">
        <button type="button" onClick={() => (window.history.length > 1 ? navigate(-1) : navigate('/'))} className={pillNeutral}>
          Quay lại
        </button>
        <Link to="/" className={pillPrimary}>
          Về trang chủ
        </Link>
      </div>
    </section>
  )
}
