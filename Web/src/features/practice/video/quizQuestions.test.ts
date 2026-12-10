import { describe, expect, test } from 'vitest'
import { isIeltsBank } from '../../ielts/parts'
import type { BankGroup } from '../types'
import { hasVideoQuiz, isVideoQuizQuestion } from './quizQuestions'

// Tester D-202, D-159: câu quiz video = câu CHOICE_ONE/CHOICE_MANY thuộc nhóm có video, cùng định nghĩa với backend (QuestionGroup.isVideoQuiz).
const group = (id: number, extra: Partial<BankGroup> = {}): BankGroup => ({
  id, title: null, instruction: null, passageHtml: null, sortOrder: id, hasAudio: false, audioDurationMs: null, ...extra,
})
const video = group(1, { hasVideo: true, videoYoutubeId: 'dQw4w9WgXcQ' })
const plain = group(2, { hasVideo: false })

describe('isVideoQuizQuestion', () => {
  test('chỉ câu chọn trong đúng nhóm có video', () => {
    expect(isVideoQuizQuestion({ type: 'CHOICE_ONE', groupId: 1 }, video)).toBe(true)
    expect(isVideoQuizQuestion({ type: 'CHOICE_MANY', groupId: 1 }, video)).toBe(true)
    expect(isVideoQuizQuestion({ type: 'CHOICE_ONE', groupId: 2 }, plain)).toBe(false)
    expect(isVideoQuizQuestion({ type: 'CHOICE_ONE', groupId: null }, undefined)).toBe(false)
    // câu của nhóm khác không được gán nhầm vào nhóm video đang hiển thị
    expect(isVideoQuizQuestion({ type: 'CHOICE_ONE', groupId: 2 }, video)).toBe(false)
  })

  test('TRUE_FALSE, câu phản xạ và kiểu cũ trong nhóm video không phải quiz', () => {
    for (const type of ['TRUE_FALSE', 'VIDEO_SHORT', 'VIDEO_CUE', 'SPEAKING', 'FILL_TEXT', 'VIDEO_CONNECTIVE', 'MCQ']) {
      expect(isVideoQuizQuestion({ type, groupId: 1 }, video)).toBe(false)
    }
  })

  test('không có cờ hasVideo thì suy từ link video (API cũ)', () => {
    expect(isVideoQuizQuestion({ type: 'CHOICE_ONE', groupId: 3 }, group(3, { videoUrl: 'https://x/v.mp4' }))).toBe(true)
    expect(isVideoQuizQuestion({ type: 'CHOICE_ONE', groupId: 4 }, group(4))).toBe(false)
  })
})

describe('hasVideoQuiz và khung IELTS', () => {
  test('bộ IELTS có câu chọn trong nhóm thường vẫn mở khung IELTS; có quiz video thì không', () => {
    const questions = [{ type: 'CHOICE_ONE', groupId: 2 }, { type: 'TRUE_FALSE', groupId: 1 }]
    expect(hasVideoQuiz(questions, [video, plain])).toBe(false)
    expect(isIeltsBank({ skill: 'READING', ielts: true, groups: [video, plain], questions })).toBe(true)
    const withQuiz = [...questions, { type: 'CHOICE_MANY', groupId: 1 }]
    expect(hasVideoQuiz(withQuiz, [video, plain])).toBe(true)
    expect(isIeltsBank({ skill: 'READING', ielts: true, groups: [video, plain], questions: withQuiz })).toBe(false)
    expect(hasVideoQuiz(withQuiz, undefined)).toBe(false)
  })
})
