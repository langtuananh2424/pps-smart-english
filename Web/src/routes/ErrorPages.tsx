import { Link, useRouteError } from 'react-router'
import { pillNeutral, pillPrimary } from '../features/practice/questions/ui'

function Screen({ title, text, onRetry }: { title: string; text: string; onRetry?: () => void }) {
  return (
    <div className="grid min-h-dvh place-items-center bg-page px-4 text-center">
      <div className="max-w-md rounded-lg border-[1.5px] border-line bg-surface p-8">
        <h1 className="text-3xl font-black text-ink">{title}</h1>
        <p className="mt-2 font-semibold text-ink-secondary">{text}</p>
        <div className="mt-6 flex flex-wrap justify-center gap-3">
          {onRetry && (
            <button type="button" onClick={onRetry} className={pillPrimary}>
              Thử lại
            </button>
          )}
          <Link to="/" className={onRetry ? pillNeutral : pillPrimary}>
            Về trang chủ
          </Link>
          <Link to="/khoa-hoc" className={pillNeutral}>
            Xem khóa học
          </Link>
        </div>
      </div>
    </div>
  )
}

export const NotFoundPage = () => <Screen title="Không tìm thấy trang" text="Đường dẫn này không tồn tại." />

export function ErrorPage() {
  const err = useRouteError()
  if (import.meta.env.DEV) console.error(err)
  return <Screen title="Đã có lỗi xảy ra" text="Vui lòng thử tải lại hoặc quay về trang chủ." onRetry={() => window.location.reload()} />
}
