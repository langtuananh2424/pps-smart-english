import { api } from '../../../lib/api'
import type { ReflexProgress } from '../types'

// D-177: lần nộp Viết cuối chưa đạt thì máy chủ trả bản sửa và cách luyện (không có điểm); chuyển vào practice/types.ts khi được phép sửa file đó.
export interface WriteHint { correctedAnswer: string; practiceTip: string }
export type ReflexView = ReflexProgress & { writeHint?: WriteHint }

// D-158: tiến độ bước Viết/Nói của một câu Video phản xạ; máy chủ quyết định bước Nói đã mở chưa.
export const fetchReflex = (attemptId: number, questionId: number) => api<ReflexView>(`/attempts/${attemptId}/video-reflex/${questionId}`)
