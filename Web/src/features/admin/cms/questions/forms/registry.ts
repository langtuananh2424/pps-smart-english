import type { ComponentType } from 'react'
import type { ChoiceDraft, Obj, QuestionType } from '../types'
import { ChoiceEditor, newChoice, TrueFalseEditor } from './choiceForms'
import { emptyGaps, GapFillEditor } from './gapFillForm'
import { emptyMatchTable, MatchEditor } from './matchForms'
import { OrderEditor } from './orderForm'
import type { EditorProps } from './props'
import { RewriteEditor, WritingEditor } from './textForms'
import { IdentifyEditor, SpotFixEditor } from './tokenForms'
import { SpeakingEditor } from './speakingForm'
import { SpeakingReflexEditor } from './speakingReflexForm'
import { PronounceWordEditor } from './pronounceWordForm'
import { ReflexClipEditor } from './reflexClipForm'

interface Shape {
  variant: string | null
  payload: Obj
  answerKey: Obj
  choices: ChoiceDraft[]
}
interface Entry {
  Editor: ComponentType<EditorProps>
  empty: () => Shape
}

const two = () => [newChoice(0), newChoice(1)]
const plain = (payload: Obj = {}, answerKey: Obj = {}, variant: string | null = null): (() => Shape) =>
  () => ({ variant, payload, answerKey, choices: [] })
const units = [
  { id: 'u1', text: '' },
  { id: 'u2', text: '' },
]

// Mỗi dạng: biểu mẫu riêng và dữ liệu rỗng ban đầu (payload/answerKey đúng dạng backend).
export const REGISTRY: Record<QuestionType, Entry> = {
  CHOICE_ONE: { Editor: ChoiceEditor, empty: () => ({ variant: null, payload: {}, answerKey: {}, choices: two() }) },
  CHOICE_MANY: { Editor: ChoiceEditor, empty: () => ({ variant: null, payload: { scoring: 'PARTIAL' }, answerKey: {}, choices: two() }) },
  TRUE_FALSE: { Editor: TrueFalseEditor, empty: plain({}, { value: 'TRUE' }, 'TF') },
  GAP_FILL: { Editor: GapFillEditor, empty: () => ({ variant: null, choices: [], ...emptyGaps() }) },
  MATCH: { Editor: MatchEditor, empty: () => ({ variant: null, choices: [], ...emptyMatchTable() }) },
  REWRITE: { Editor: RewriteEditor, empty: plain({ sentence: '' }) },
  PICK_IN_TEXT: { Editor: IdentifyEditor, empty: plain({ tokens: [], select: 'PHRASE', scoring: 'PARTIAL' }, { spans: [] }) },
  FIX_ERROR: { Editor: SpotFixEditor, empty: plain({ tokens: [] }, { corrections: [] }) },
  ORDER: { Editor: OrderEditor, empty: plain({ units, join: 'SPACE' }, { accepted: [''] }) },
  WRITING: { Editor: WritingEditor, empty: plain({ task: '', requiredWords: 150, ieltsTask: 'TASK2' }) },
  SPEAKING: { Editor: SpeakingEditor, empty: plain({ part: 1, prompt: '' }) },
  SPEAKING_REFLEX: { Editor: SpeakingReflexEditor, empty: plain({ prompt: '' }) },
  PRONOUNCE_WORD: { Editor: PronounceWordEditor, empty: plain({ word: '' }) },
  REFLEX_CLIP: { Editor: ReflexClipEditor, empty: plain({ prompt: '' }) },
}
