import type { ComponentType } from 'react'
import type { ChoiceDraft, Obj, QuestionType } from '../types'
import { ChoiceEditor, newChoice, TrueFalseEditor } from './choiceForms'
import { emptyGaps, GapFillEditor } from './gapFillForm'
import { LetterOrderEditor } from './letterOrderForm'
import { ListenRecordEditor } from './listenRecordForm'
import { MatchEditor, MatchOptionsEditor } from './matchForms'
import { PickEditor } from './pickForms'
import type { EditorProps } from './props'
import { RewriteEditor, SpeakingEditor, WritingEditor } from './textForms'
import { BuildEditor, IdentifyEditor, SpotFixEditor } from './tokenForms'
import { SpeakingReflexEditor } from './speakingReflexForm'
import { VideoReflexEditor } from './videoReflexForm'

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
const blocks = [
  { id: 'b1', text: '' },
  { id: 'b2', text: '' },
]

const pick = (answerKey: Obj = {}): Entry => ({ Editor: PickEditor, empty: plain({}, answerKey) })

// Mỗi dạng: biểu mẫu riêng và dữ liệu rỗng ban đầu (payload/answerKey đúng dạng backend).
export const REGISTRY: Record<QuestionType, Entry> = {
  CHOICE_ONE: { Editor: ChoiceEditor, empty: () => ({ variant: null, payload: {}, answerKey: {}, choices: two() }) },
  CHOICE_MANY: { Editor: ChoiceEditor, empty: () => ({ variant: null, payload: { scoring: 'PARTIAL' }, answerKey: {}, choices: two() }) },
  TRUE_FALSE: { Editor: TrueFalseEditor, empty: plain({}, { value: 'TRUE' }, 'TF') },
  GAP_FILL: { Editor: GapFillEditor, empty: () => ({ variant: null, choices: [], ...emptyGaps() }) },
  MATCH_OPTIONS: {
    Editor: MatchOptionsEditor,
    empty: plain(
      { items: [{ id: 'i1', text: '' }], options: [{ id: 'o1', text: '' }, { id: 'o2', text: '' }], scoring: 'PARTIAL' },
      { matches: {} },
    ),
  },
  CONNECTIVE_MATCH: {
    Editor: MatchEditor,
    empty: plain({ left: [{ id: 'l1', text: '' }], right: [{ id: 'r1', text: '' }] }, { pairs: {} }),
  },
  CONNECTIVE_REWRITE: { Editor: RewriteEditor, empty: plain({ sentence: '', requiredWord: '' }) },
  GRAMMAR_IDENTIFY: { Editor: IdentifyEditor, empty: plain({ tokens: [] }, { spans: [] }) },
  GRAMMAR_SPOT_FIX: { Editor: SpotFixEditor, empty: plain({ tokens: [] }, { corrections: [] }) },
  GRAMMAR_BUILD: { Editor: BuildEditor, empty: plain({ blocks }, { order: ['b1', 'b2'] }) },
  GRAMMAR_REWRITE: { Editor: RewriteEditor, empty: plain({ sentence: '', requiredElement: '' }) },
  WRITING: { Editor: WritingEditor, empty: plain({ task: '', requiredWords: 150, ieltsTask: 'TASK2' }) },
  SPEAKING: { Editor: SpeakingEditor, empty: plain({ part: 1, prompt: '' }) },
  SPEAKING_REFLEX: { Editor: SpeakingReflexEditor, empty: plain({ prompt: '' }) },
  LISTEN_RECORD: { Editor: ListenRecordEditor, empty: plain({ prompt: '' }) },
  VIDEO_SHORT: { Editor: VideoReflexEditor, empty: plain({ prompt: '' }) },
  VIDEO_CUE: { Editor: VideoReflexEditor, empty: plain({ prompt: '', cue: '' }) },
  VIDEO_DISCUSS: { Editor: VideoReflexEditor, empty: plain({ prompt: '', instruction: '' }) },
  VIDEO_PICTURE: { Editor: VideoReflexEditor, empty: plain({ prompt: '' }) },
  LETTER_ORDER: { Editor: LetterOrderEditor, empty: plain({ letters: [] }, { word: '' }) },
  // Dạng chọn một mục từ danh sách của bố cục nhóm dùng chung một biểu mẫu, cấu hình ở pickForms.
  IELTS_MATCH_INFO: pick(),
  IELTS_MATCH_HEADINGS: pick(),
  IELTS_MATCH_FEATURES: pick(),
  IELTS_MATCH_ENDINGS: pick(),
  IELTS_MATCHING: pick(),
  IELTS_MAP: pick(),
}
