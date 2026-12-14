import { Link, useSearchParams } from 'react-router'
import logo from '../../assets/logo-pps.png'
import { TERMS, type LegalDoc } from './content'

const tab = (on: boolean) =>
  `flex min-h-11 flex-1 items-center justify-center rounded-full px-4 text-sm font-extrabold ${on ? 'bg-brand-soft text-brand-strong' : 'text-ink-secondary hover:bg-subtle'}`

const date = (d: string) => new Intl.DateTimeFormat('vi-VN', { dateStyle: 'long' }).format(new Date(`${d}T00:00:00`))

function Doc({ doc }: { doc: LegalDoc }) {
  return (
    <article aria-labelledby="terms-title" className="flex flex-col gap-4">
      <header>
        <h1 id="terms-title" className="text-[28px] font-black leading-[36px] text-ink">{doc.title}</h1>
        <p className="mt-1 text-sm font-semibold text-ink-secondary">
          Áp dụng cho: {doc.audience} · Phiên bản {doc.version}
          {doc.effectiveDate && ` · Hiệu lực từ ${date(doc.effectiveDate)}`}
        </p>
      </header>
      {doc.sections.length === 0 ? (
        <p role="status" className="rounded-md bg-reward-bg p-4 font-bold text-reward-fg">
          Nội dung chính thức đang được bộ phận pháp chế hoàn thiện. Trang này sẽ cập nhật trước khi phát hành. Khi bạn chấp thuận,
          hệ thống lưu thời điểm và phiên bản {doc.version} để đối chiếu về sau.
        </p>
      ) : (
        doc.sections.map((s, i) => (
          <section key={s.heading} aria-labelledby={`terms-s${i}`} className="flex flex-col gap-2">
            <h2 id={`terms-s${i}`} className="text-lg font-black text-ink">{s.heading}</h2>
            {s.paragraphs.map((p, j) => <p key={j} className="font-medium leading-7 text-ink">{p}</p>)}
          </section>
        ))
      )}
    </article>
  )
}

// HV-AUTH-01: trang điều khoản công khai, mở từ form đăng ký (tab mới). ?nhom=duoi-18 chọn bộ cho người dưới 18 tuổi.
export function TermsPage() {
  const [params, setParams] = useSearchParams()
  const minor = params.get('nhom') === 'duoi-18'
  const pick = (m: boolean) => setParams(m ? { nhom: 'duoi-18' } : {}, { replace: true })
  return (
    <div className="min-h-dvh bg-page px-3 py-6 sm:px-6">
      <div className="mx-auto flex max-w-3xl flex-col gap-5">
        <Link to="/" className="self-start">
          <img src={logo} alt="PPS Smart English" className="h-9 w-auto" />
        </Link>
        <nav aria-label="Bộ điều khoản" className="flex gap-1 rounded-full border border-line bg-surface p-1">
          <button type="button" aria-pressed={!minor} onClick={() => pick(false)} className={tab(!minor)}>Từ 18 tuổi</button>
          <button type="button" aria-pressed={minor} onClick={() => pick(true)} className={tab(minor)}>Dưới 18 tuổi</button>
        </nav>
        <div className="rounded-lg border-[1.5px] border-line bg-surface p-5 sm:p-8">
          <Doc doc={minor ? TERMS.minor : TERMS.adult} />
        </div>
      </div>
    </div>
  )
}
