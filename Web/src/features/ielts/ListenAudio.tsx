import { GroupAudio } from '../practice/listening/GroupAudio'
import type { Bank, BankGroup } from '../practice/types'

interface Props { bank: Bank; group: BankGroup; attemptId: number; disabled: boolean; exam: boolean; partNo: number }

// Audio của phần Listening, luôn hiện đầu trang (Figma 283:3438).
export function ListenAudio({ bank, group, attemptId, disabled, exam, partNo }: Props) {
  // D-151: lượt Mô phỏng thi trên bộ FREE nghe theo luật thi (máy chủ đếm lượt)
  const playback = bank.playbackMode ?? 'FREE'
  return <GroupAudio key={group.id} attemptId={attemptId} group={group} mode={exam && playback === 'FREE' ? 'EXAM' : playback} defaultLimit={bank.playLimit} disabled={disabled} variant="bar" partNo={partNo} />
}
