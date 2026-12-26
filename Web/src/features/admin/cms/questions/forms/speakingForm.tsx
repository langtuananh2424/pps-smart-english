import { DropdownSelect } from '../../../../../components/DropdownSelect'
import { speakingVariant, speakingVariantList } from '../../../../exercises/questionTypes'
import { Labeled, smInput } from '../fields'
import { ListenRecordEditor } from './listenRecordForm'
import type { EditorProps } from './props'
import { FreeSpeakingEditor } from './textForms'
import { VideoReflexEditor } from './videoReflexForm'

// Payload rỗng của từng biến thể (đúng dạng SpeakingValidator); đổi biến thể thì làm lại payload vì trường khác nhau.
export const emptySpeaking = (variant: string | null): { payload: Record<string, unknown> } => ({
  payload: !variant ? { part: 1, prompt: '' } : { prompt: '', ...(variant === 'VIDEO_CUE' ? { cue: '' } : variant === 'VIDEO_DISCUSS' ? { instruction: '' } : {}) },
})

// D-202: SPEAKING gồm nói tự do (part 1–3), nghe rồi ghi âm (AFTER_AUDIO) và Video phản xạ (VIDEO_*).
export function SpeakingEditor(props: EditorProps) {
  const { draft, patch } = props
  const info = speakingVariant(draft.variant)
  return (
    <div className="flex flex-col gap-3">
      {/* D-262: đề đầu vào chỉ có Nói tự do; giữ ô chọn nếu câu cũ đang có biến thể để đổi lại được. */}
      {(!props.placement || draft.variant) && <Labeled label="Biến thể" htmlFor="sp-variant">
        <DropdownSelect id="sp-variant" className={smInput} value={draft.variant ?? ''} onChange={(e) => patch({ variant: e.target.value || null, answerKey: {}, ...emptySpeaking(e.target.value || null) })}>
          <option value="">Nói tự do</option>
          {speakingVariantList.map((v) => <option key={v.code} value={v.code}>{v.label}</option>)}
        </DropdownSelect>
      </Labeled>}
      {!info ? <FreeSpeakingEditor {...props} /> : info.code === 'AFTER_AUDIO' ? <ListenRecordEditor {...props} /> : <VideoReflexEditor key={info.code} {...props} />}
    </div>
  )
}
