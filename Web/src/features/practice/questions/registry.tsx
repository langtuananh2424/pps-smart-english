import type { ComponentType } from 'react'
import type { Answer, Question, QuestionProps } from '../types'
import { Build, buildAnswered } from './Build'
import { ChoiceMulti, choiceMultiAnswered } from './ChoiceMulti'
import { GapFill, gapFillAnswered } from './GapFill'
import { Identify, identifyAnswered } from './Identify'
import { Match, matchAnswered, matchComplete } from './Match'
import { MatchOptions, matchOptionsAnswered } from './MatchOptions'
import { Mcq, mcqAnswered } from './Mcq'
import { Rewrite, rewriteAnswered } from './Rewrite'
import { SpotFix, spotFixAnswered } from './SpotFix'
import { TrueFalse, trueFalseAnswered } from './TrueFalse'
import { LetterOrder, letterOrderAnswered } from './LetterOrder'
import { MatchPick, pickAnswered } from './PickKinds'
import { Unsupported } from './Unsupported'

interface Renderer {
  Component: ComponentType<QuestionProps>
  answered: (v: Answer | undefined) => boolean
  readyToCheck?: (question: Question, value: Answer | undefined) => boolean
}

// Strategy: thêm dạng mới chỉ cần thêm một dòng ở đây.
const renderers: Record<string, Renderer> = {
  CONNECTIVE_MATCH: { Component: Match, answered: matchAnswered, readyToCheck: matchComplete },
  CONNECTIVE_REWRITE: { Component: Rewrite, answered: rewriteAnswered },
  GRAMMAR_IDENTIFY: { Component: Identify, answered: identifyAnswered },
  GRAMMAR_SPOT_FIX: { Component: SpotFix, answered: spotFixAnswered },
  GRAMMAR_BUILD: { Component: Build, answered: buildAnswered },
  GRAMMAR_REWRITE: { Component: Rewrite, answered: rewriteAnswered },
  CHOICE_ONE: { Component: Mcq, answered: mcqAnswered },
  CHOICE_MANY: { Component: ChoiceMulti, answered: choiceMultiAnswered },
  TRUE_FALSE: { Component: TrueFalse, answered: trueFalseAnswered },
  GAP_FILL: { Component: GapFill, answered: gapFillAnswered },
  MATCH_OPTIONS: { Component: MatchOptions, answered: matchOptionsAnswered },
  LETTER_ORDER: { Component: LetterOrder, answered: letterOrderAnswered },
  ...Object.fromEntries(
    ['IELTS_MATCH_INFO', 'IELTS_MATCH_HEADINGS', 'IELTS_MATCH_FEATURES', 'IELTS_MATCH_ENDINGS', 'IELTS_MATCHING', 'IELTS_MAP'].map((t) => [t, { Component: MatchPick, answered: pickAnswered }]),
  ),
}

export const rendererOf = (type: string): Renderer => renderers[type] ?? { Component: Unsupported, answered: () => false }
// Câu làm ở màn khác (Viết/Nói) không tính vào số câu chưa làm.
export const isAnswerable = (type: string) => type in renderers
export const isAnswered = (type: string, v: Answer | undefined) => rendererOf(type).answered(v)

export function canCheckAnswer(question: Question, value: Answer | undefined) {
  const renderer = rendererOf(question.type)
  return renderer.readyToCheck?.(question, value) ?? renderer.answered(value)
}
