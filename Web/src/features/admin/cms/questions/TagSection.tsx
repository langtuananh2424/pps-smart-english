import { useState } from 'react'
import { labelCls } from '../staffForm'
import { Err } from './fields'
import type { GrammarElement, TopicTag } from './types'
import { TOPIC_TAGS } from './types'

export const MAX_GRAMMAR_TAGS = 8
const chip = 'flex min-h-11 md:min-h-9 items-center gap-1.5 rounded-[8px] border border-line px-2.5 text-[13px] font-bold text-ink'

interface Props {
  topicTags: TopicTag[]
  grammarCodes: string[]
  elements: GrammarElement[]
  onTopic: (tag: TopicTag) => void
  onGrammar: (code: string) => void
  topicErrors: string[]
  grammarErrors: string[]
}

// Thẻ phân loại không bắt buộc: gập mặc định, tự mở khi câu đã có thẻ.
export function TagSection({ topicTags, grammarCodes, elements, onTopic, onGrammar, topicErrors, grammarErrors }: Props) {
  const [open, setOpen] = useState(() => topicTags.length + grammarCodes.length > 0)
  const full = grammarCodes.length >= MAX_GRAMMAR_TAGS
  return (
    <div className="flex flex-col gap-2">
      <button type="button" aria-expanded={open} onClick={() => setOpen((v) => !v)} className="self-start text-left text-[13px] font-extrabold text-brand-strong">
        {open ? '▾' : '▸'} Phân loại (không bắt buộc)
      </button>
      {open && (
        <>
          <fieldset className="flex flex-col gap-1.5">
            <legend className={labelCls}>Thẻ chủ đề</legend>
            <div className="flex flex-wrap gap-2">
              {TOPIC_TAGS.map(({ code, label }) => (
                <label key={code} className={chip}>
                  <input type="checkbox" checked={topicTags.includes(code)} onChange={() => onTopic(code)} />
                  {label}
                </label>
              ))}
            </div>
            <Err list={topicErrors} />
          </fieldset>
          <fieldset className="flex flex-col gap-1.5">
            <legend className={labelCls}>
              Thẻ yếu tố ngữ pháp {full && <span className="font-extrabold text-reward-fg">· Tối đa {MAX_GRAMMAR_TAGS}</span>}
            </legend>
            <div className="flex flex-wrap gap-2">
              {elements.map((el) => {
                const on = grammarCodes.includes(el.code)
                return (
                  <label key={el.code} className={`${chip} ${!on && full ? 'opacity-50' : ''}`}>
                    <input type="checkbox" checked={on} disabled={!on && full} onChange={() => onGrammar(el.code)} />
                    {el.name}
                  </label>
                )
              })}
            </div>
            <Err list={grammarErrors} />
          </fieldset>
        </>
      )}
    </div>
  )
}
