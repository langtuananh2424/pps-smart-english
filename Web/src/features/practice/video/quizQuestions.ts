import { usesChoices } from '../../exercises/questionTypes'
import type { BankGroup, Question } from '../types'

export function isVideoQuizQuestion(question: Pick<Question, 'type' | 'groupId'>, group?: BankGroup) {
  return usesChoices(question.type) && group != null && question.groupId === group.id
    && (group.hasVideo ?? Boolean(group.videoUrl || group.videoYoutubeId))
}

export const hasVideoQuiz = (questions: Pick<Question, 'type' | 'groupId'>[], groups?: BankGroup[]) =>
  groups?.some((group) => questions.some((q) => isVideoQuizQuestion(q, group))) ?? false
