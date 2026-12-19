import type { ComponentType } from 'react'
import type { Answer, Question, QuestionProps } from '../types'
import { ChoiceMulti, choiceMultiAnswered } from './ChoiceMulti'
import { GapFill, gapFillAnswered } from './GapFill'
import { Identify, identifyAnswered } from './Identify'
import { linesComplete, Match, matchAnswered } from './Match'
import { Mcq, mcqAnswered } from './Mcq'
import { Rewrite, rewriteAnswered } from './Rewrite'
import { SpotFix, spotFixAnswered } from './SpotFix'
import { TrueFalse, trueFalseAnswered } from './TrueFalse'
import { Order, orderAnswered } from './Order'
import { PronounceWord, pronounceAnswered } from './PronounceWord'
import { Unsupported } from './Unsupported'

interface Renderer {
  Component: ComponentType<QuestionProps>
  answered: (v: Answer | undefined) => boolean
  readyToCheck?: (question: Question, value: Answer | undefined) => boolean
}

// Strategy: thêm dạng mới chỉ cần thêm một dòng ở đây.
const renderers: Record<string, Renderer> = {
  REWRITE: { Component: Rewrite, answered: rewriteAnswered },
  PICK_IN_TEXT: { Component: Identify, answered: identifyAnswered },
  FIX_ERROR: { Component: SpotFix, answered: spotFixAnswered },
  ORDER: { Component: Order, answered: orderAnswered },
  CHOICE_ONE: { Component: Mcq, answered: mcqAnswered },
  CHOICE_MANY: { Component: ChoiceMulti, answered: choiceMultiAnswered },
  TRUE_FALSE: { Component: TrueFalse, answered: trueFalseAnswered },
  GAP_FILL: { Component: GapFill, answered: gapFillAnswered },
  // LINES chỉ cho kiểm tra khi đã nối đủ; BUTTONS kiểm tra được khi có câu trả lời.
  MATCH: { Component: Match, answered: matchAnswered, readyToCheck: (q, v) => (q.payload?.display === 'LINES' ? linesComplete(q, v) : matchAnswered(v)) },
  PRONOUNCE_WORD: { Component: PronounceWord, answered: pronounceAnswered }, // D-240
}

export const rendererOf = (type: string): Renderer => renderers[type] ?? { Component: Unsupported, answered: () => false }
// Câu làm ở màn khác (Viết/Nói) không tính vào số câu chưa làm.
export const isAnswerable = (type: string) => type in renderers
export const isAnswered = (type: string, v: Answer | undefined) => rendererOf(type).answered(v)

export function canCheckAnswer(question: Question, value: Answer | undefined) {
  const renderer = rendererOf(question.type)
  return renderer.readyToCheck?.(question, value) ?? renderer.answered(value)
}
