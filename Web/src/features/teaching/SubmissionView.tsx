import { Card } from '../../components/staff'
import type { Submission } from './submissionApi'

// Bài làm của học viên và nhận xét của Cam (D-141).
// shortcut: hiển thị gọn thay vì dùng WritingResult/SpeakingResult (hai màn đó gắn với nút Viết lại, điều hướng của học viên); tách phần hiển thị khi cần chấm theo tiêu chí.
export function SubmissionView({ s }: { s: Submission }) {
  const w = s.writing
  const sp = s.speaking
  const r = sp?.result
  return (
    <>
      <Card title="Bài làm của học viên">
        <div className="flex flex-col gap-2 text-[13px]">
          {w && <p className="whitespace-pre-wrap text-ink">{w.finalText ?? w.draft}</p>}
          {sp && (
            <>
              {s.audioDeleted || !sp.audioUrl ? (
                <p className="text-ink-secondary">Bản ghi đã xóa</p>
              ) : (
                <audio controls src={sp.audioUrl} aria-label="Bản ghi âm của học viên" className="w-full" />
              )}
              {r?.transcript && <p className="whitespace-pre-wrap text-ink">{r.transcript}</p>}
            </>
          )}
        </div>
      </Card>
      <Card title="Nhận xét của Cam">
        <div className="flex flex-col gap-2 text-[13px]">
          {w?.grade && (
            <>
              <p className="font-bold text-ink">Điểm: {Math.round(w.grade.scorePercent)}%</p>
              {w.grade.feedback && <p className="whitespace-pre-wrap text-ink-secondary">{w.grade.feedback}</p>}
            </>
          )}
          {sp && (r?.status === 'GRADED' ? (
            <>
              {r.overall != null && <p className="font-bold text-ink">Điểm: {r.overall}</p>}
              {r.feedback && <p className="whitespace-pre-wrap text-ink-secondary">{r.feedback}</p>}
            </>
          ) : (
            <p className="text-ink-secondary">Chưa có nhận xét.</p>
          ))}
          {w && !w.grade && <p className="text-ink-secondary">Cam đang chấm bài.</p>}
        </div>
      </Card>
    </>
  )
}
