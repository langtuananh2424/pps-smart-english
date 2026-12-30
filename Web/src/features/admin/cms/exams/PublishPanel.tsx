import { useState } from 'react'
import cam from '../../../../assets/cam-chao.png'
import { Button, Card, KeyValue, Status } from '../../../../components/staff'
import { examApi, isPlacement, SKILL_LABEL, useBandRules, useCefrRules, useExamWrite, useLevelRules, usePlacementBankRules, type BankDetail } from './api'
import { RetryError } from '../../ui'
import { isManual, missingSkills, publishBlockers } from './rules'
import { ErrorText } from './ui'

// Figma 482:17489: xác nhận ngừng xuất bản.
function ConfirmCard({ title, lines, confirm, busy, onConfirm, onCancel }: { title: string; lines: string[]; confirm: string; busy: boolean; onConfirm: () => void; onCancel: () => void }) {
  return (
    <section role="alertdialog" aria-label={title} className="flex w-full max-w-[400px] flex-col items-center gap-3 self-center rounded-[12px] border border-line bg-page p-6 text-center">
      <img src={cam} alt="" className="size-28 rounded-full bg-subtle object-contain" />
      <h2 className="text-[18px] font-extrabold text-ink">{title}</h2>
      {lines.map((l) => (
        <p key={l} className="text-[13px] text-ink-secondary">
          {l}
        </p>
      ))}
      <div className="flex flex-wrap justify-center gap-3">
        <Button variant="primary" disabled={busy} onClick={onConfirm}>
          {confirm}
        </Button>
        <Button onClick={onCancel}>Hủy</Button>
      </div>
    </section>
  )
}

// FR-ADM-06 (Figma 482:17381): tóm tắt đề, kiểm điều kiện, xuất bản / ngừng xuất bản.
export function PublishPanel({ detail }: { detail: BankDetail }) {
  const { bank, questions } = detail
  const placement = isPlacement(bank)
  const needsBand = placement && bank.placementKind === 'IELTS'
  const rules = useBandRules(needsBand)
  const ownRules = usePlacementBankRules(bank.id, needsBand)
  const bandTables = needsBand ? [rules, ownRules] : []
  const bandsLoading = bandTables.some((r) => !r.isSuccess || r.isFetching)
  const bandsReady = needsBand && rules.isSuccess && ownRules.isSuccess
  const cefr = placement && bank.placementKind === 'CEFR'
  const levelRules = useLevelRules(bank.id, cefr)
  const cefrRules = useCefrRules(cefr)
  const levelsLoading = cefr && [levelRules, cefrRules].some((r) => !r.isSuccess || r.isFetching)
  const levelsReady = cefr && levelRules.isSuccess && cefrRules.isSuccess
  const write = useExamWrite(({ published }: { published: boolean }) => examApi.setPublished(bank, published))
  const [confirm, setConfirm] = useState(false)

  const published = bank.status === 'PUBLISHED'
  const bySkill = new Map<string, number>()
  questions.forEach((q) => bySkill.set(q.skill, (bySkill.get(q.skill) ?? 0) + 1))
  const blockers = publishBlockers(bank.questionCount, bandsReady, questions, [...(rules.data ?? []), ...(ownRules.data ?? [])], levelsReady ? levelRules.data : undefined, cefrRules.data)
  // Đề không có bảng riêng mà bảng chung còn thiếu: chỉ cảnh báo.
  const unmapped = levelsReady && levelRules.data.length === 0 ? missingSkills(questions, cefrRules.data) : []
  // D-262: đề đầu vào phải có ít nhất một câu tự chấm.
  if (placement && questions.length > 0 && questions.every(isManual)) blockers.push('Cần ít nhất 1 câu tự chấm.')
  const run = (p: boolean) => write.mutate({ published: p }, { onSettled: () => setConfirm(false) })

  if (confirm) {
    return (
      <ConfirmCard
        title="Xác nhận ngừng xuất bản"
        lines={['Đề sẽ chuyển sang trạng thái bản nháp.', 'Học viên không còn thấy đề này.']}
        confirm="Xác nhận ngừng xuất bản"
        busy={write.isPending}
        onConfirm={() => run(false)}
        onCancel={() => setConfirm(false)}
      />
    )
  }

  return (
    <Card title="Xem trước và xuất bản">
      <div className="flex flex-col gap-3">
        <KeyValue
          columns={2}
          items={[
            { label: 'Loại đề', value: placement ? `Đầu vào · ${bank.placementKind}` : 'Đề thi trong khóa' },
            { label: 'Số câu', value: bank.questionCount },
            { label: 'Kỹ năng', value: [...bySkill].map(([s, n]) => `${SKILL_LABEL[s] ?? s}: ${n}`).join(', ') || 'Chưa có' },
            { label: 'Thời gian', value: bank.timeLimitSec ? `${Math.round((bank.timeLimitSec / 60) * 10) / 10} phút` : 'Không giới hạn' },
            { label: 'Trạng thái', value: <Status tone={published ? 'success' : 'neutral'}>{published ? 'Xuất bản' : 'Nháp'}</Status> },
          ]}
        />
        {!published && blockers.length > 0 && (
          <ul role="alert" className="rounded-[8px] bg-reward-bg p-3 text-[13px] font-bold text-reward-fg">
            {blockers.map((b) => (
              <li key={b}>{b}</li>
            ))}
          </ul>
        )}
        {!published && unmapped.length > 0 && <p className="rounded-[8px] bg-reward-bg p-3 text-[13px] text-reward-fg">Bảng chung chưa có mốc cho {unmapped.map((s) => SKILL_LABEL[s] ?? s).join(', ')}: chỉ có %, chưa có trình độ.</p>}
        {!published && cefr && cefrRules.isError && <RetryError error={cefrRules.error} onRetry={() => cefrRules.refetch()} />}
        {published && <p className="rounded-[8px] bg-reward-bg p-3 text-[13px] text-reward-fg">Nếu thay đổi đáp án, hệ thống sẽ chấm lại bài đã nộp.</p>}
        {/* Bảng riêng tải lỗi thì khối bảng riêng đã báo. */}
        {!published && needsBand && rules.isError && <RetryError error={rules.error} onRetry={() => rules.refetch()} />}
        <ErrorText error={write.error} />
        <div className="flex flex-wrap gap-3">
          {published ? (
            <Button onClick={() => setConfirm(true)}>Ngừng xuất bản</Button>
          ) : (
            <Button variant="primary" disabled={blockers.length > 0 || write.isPending || bandsLoading || levelsLoading} onClick={() => run(true)}>
              Xuất bản
            </Button>
          )}
        </div>
      </div>
    </Card>
  )
}
