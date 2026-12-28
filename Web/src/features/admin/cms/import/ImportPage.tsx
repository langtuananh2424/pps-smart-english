import { useState } from 'react'
import { useParams } from 'react-router'
import { PageHeader } from '../../../../components/staff'
import { useBank } from '../questions/api'
import type { ImportInput, ImportResult, PreviewResult } from './api'
import { HistoryPanel } from './HistoryPanel'
import { InputStep } from './InputStep'
import type { Picked } from './mediaFiles'
import { PreviewStep } from './PreviewStep'
import { ResultStep } from './ResultStep'

const SUBS = { input: 'Chọn cách nhập rồi dán nội dung hoặc tải file lên.', preview: 'Kiểm tra từng dòng trước khi nhập.', result: '' }

// FR-ADM-02, D-133: trình hướng dẫn nhập hàng loạt. Văn bản dán được giữ lại để sửa rồi kiểm tra lại.
export function ImportPage() {
  const { bankId = '' } = useParams()
  const [text, setText] = useState('')
  const [media, setMedia] = useState<Picked[]>([])
  const [preview, setPreview] = useState<PreviewResult | null>(null)
  const [result, setResult] = useState<ImportResult | null>(null)
  const bank = useBank(bankId).data?.bank
  const placement = bank?.purpose === 'PLACEMENT'
  const home = `/quan-tri/cms/${placement ? 'de-thi' : 'ngan-hang'}`
  const step = result ? 'result' : preview ? 'preview' : 'input'

  const onPreview = (p: PreviewResult, input: ImportInput) => {
    if (input.kind === 'PASTE') setText(input.text)
    setPreview(p)
  }
  const reset = () => {
    setPreview(null)
    setResult(null)
  }
  const again = () => {
    setText('')
    setMedia([])
    reset()
  }

  return (
    <div className="flex flex-col gap-4">
      <PageHeader
        title="Nhập câu hỏi"
        subtitle={SUBS[step]}
        breadcrumb={[
          { label: placement ? 'Đề thi' : 'Bộ câu hỏi', to: home },
          ...(bank ? [{ label: bank.title, to: `${home}/${bankId}` }] : []),
          { label: 'Nhập hàng loạt' },
        ]}
      />
      {step === 'input' && <InputStep bankId={bankId} text={text} onText={setText} media={media} onMedia={setMedia} onPreview={onPreview} />}
      {step === 'preview' && preview && <PreviewStep bankId={bankId} preview={preview} onBack={reset} onDone={setResult} />}
      {step === 'result' && result && <ResultStep bankHref={`${home}/${bankId}`} result={result} onAgain={again} />}
      <HistoryPanel bankId={bankId} />
    </div>
  )
}
