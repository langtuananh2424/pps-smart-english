import { DropdownSelect } from '../../../../../components/DropdownSelect'
import { Labeled, smInput } from '../fields'
import { layoutChoices } from '../layout/layoutModel'
import type { EditorProps } from './props'

// Nhãn ô nhập đề theo biến thể; payload luôn là {item}.
const FIELD: Record<string, string> = {
  MATCH_INFO: 'Phát biểu',
  MATCH_HEADINGS: 'Đoạn (ví dụ Paragraph B)',
  MATCH_FEATURES: 'Phát biểu',
  MATCH_ENDINGS: 'Nửa đầu câu',
  MATCHING: 'Phát biểu',
  MAP: 'Tên địa điểm (ví dụ Café)',
}

// MATCH Cách B: chọn một mục từ danh sách của bố cục nhóm (OPTIONS hoặc MAP); answerKey {option}.
export function PickEditor({ draft, patch, layout }: EditorProps) {
  const chosen: string = draft.answerKey.option ?? ''
  const choices = layoutChoices(layout, layout?.kind === 'MAP' ? 'points' : 'options')
  return (
    <div className="flex flex-col gap-3">
      <Labeled label={FIELD[draft.variant ?? ''] ?? 'Mục cần nối'} htmlFor="q-field">
        <input id="q-field" className={smInput} value={draft.payload.item ?? ''} onChange={(e) => patch({ payload: { item: e.target.value } })} />
      </Labeled>
      <Labeled label="Đáp án đúng" htmlFor="q-pick" hint={choices.length ? undefined : 'Chọn nhóm câu có bố cục lựa chọn trước.'}>
        <DropdownSelect id="q-pick" className={smInput} value={chosen} onChange={(e) => patch({ answerKey: { option: e.target.value } })}>
          <option value="">Chọn đáp án</option>
          {choices.map((c) => (
            <option key={c.id} value={c.id}>
              {c.id}
              {c.text ? `. ${c.text}` : ''}
            </option>
          ))}
        </DropdownSelect>
      </Labeled>
    </div>
  )
}
