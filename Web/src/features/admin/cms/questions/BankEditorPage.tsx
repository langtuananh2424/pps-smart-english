import { useCallback, useContext, useEffect, useRef, useState } from 'react'
import { useNavigate, useParams } from 'react-router'
import { Button, ButtonLink, PageHeader, Status, staffIcon } from '../../../../components/staff'
import { AdminDialog, confirmDiscard } from '../../AdminDialog'
import { Loading, RetryError, WriteError } from '../../ui'
import { bankWrites, useBank, useCmsWrite, useGrammarElements } from './api'
import { BankForm } from './BankForm'
import { DirtyContext } from './dirty'
import { ForcedListeningPanel } from './ForcedListeningPanel'
import { GroupForm } from './GroupForm'
import { GroupPreviewDialog } from './GroupPreviewDialog'
import { QuestionForm } from './QuestionForm'
import { QuestionList, type Selection } from './QuestionList'
import type { BankDetail } from './types'

// inModal: đang ở popup (nút đóng do vỏ popup vẽ), bỏ "Quay lại" và breadcrumb để không rời popup.
function Editor({ detail, inModal = false }: { detail: BankDetail; inModal?: boolean }) {
  const { bank, questions, groups } = detail
  const navigate = useNavigate()
  const elements = useGrammarElements().data ?? []
  const [showProps, setShowProps] = useState(false)
  // Hộp "Thuộc tính bộ": báo dirty cho cả popup bên ngoài (nếu có) và giữ cờ riêng để hỏi trước khi đóng.
  const outerReport = useContext(DirtyContext)
  const propsDirty = useRef(false)
  const reportProps = useCallback((k: string, d: boolean) => {
    if (k === 'bank') propsDirty.current = d
    outerReport?.(k, d)
  }, [outerReport])
  const closeProps = () => confirmDiscard(propsDirty.current, 'Bỏ thay đổi?') && setShowProps(false)
  const [nonce, setNonce] = useState(0)
  const [preview, setPreview] = useState<number | null>(null) // D-215: nhóm đang xem cả bài
  const first = [...questions].sort((a, b) => a.sortOrder - b.sortOrder)[0]
  const [sel, setSel] = useState<Selection>(first ? { k: 'q', id: first.id } : { k: 'newQ' })
  const toggle = useCmsWrite(() => bankWrites.setPublished(bank.id, bank.status !== 'PUBLISHED'))
  const live = bank.status === 'PUBLISHED'
  // Lỗi xuất bản cũ (vd thiếu câu hỏi) hết đúng khi nội dung bộ đổi, nên xóa đi.
  const resetToggle = toggle.reset
  useEffect(() => resetToggle(), [questions, groups, resetToggle])
  const isSet = bank.purpose === 'PRACTICE_SET'
  const select = (s: Selection) => {
    setNonce((n) => n + 1)
    setSel(s)
  }
  const question = sel.k === 'q' ? questions.find((q) => q.id === sel.id) : undefined
  const group = sel.k === 'g' ? groups.find((g) => g.id === sel.id) : undefined
  const nextSort = questions.reduce((m, q) => Math.max(m, q.sortOrder + 1), 0)

  return (
    <div className="flex flex-col gap-4">
      <PageHeader
        title={bank.title}
        status={<Status tone={live ? 'success' : 'neutral'}>{live ? 'Xuất bản' : 'Nháp'}</Status>}
        breadcrumb={isSet && !inModal ? [{ label: 'Đề luyện tập', to: `/quan-tri/cms/luyen-tap/${bank.id}` }, { label: bank.title }] : undefined}
        actions={
          <>
            {!isSet && !inModal && (
              <Button variant="ghost" icon={staffIcon.chevronLeft} onClick={() => navigate(-1)}>
                Quay lại
              </Button>
            )}
            {!isSet && (
              <Button onClick={() => setShowProps((v) => !v)} icon={staffIcon.settings}>
                Thuộc tính bộ
              </Button>
            )}
            <ButtonLink to={`/quan-tri/cms/ngan-hang/${bank.id}/nhap-hang-loat`} icon={staffIcon.upload}>
              Nhập hàng loạt
            </ButtonLink>
            <Button variant={live ? 'secondary' : 'primary'} disabled={toggle.isPending} onClick={() => toggle.mutate()}>
              {live ? 'Ngừng xuất bản' : 'Xuất bản'}
            </Button>
          </>
        }
      />
      {toggle.isError && <WriteError error={toggle.error} />}
      {showProps && (
        <AdminDialog title="Thuộc tính bộ câu hỏi" wide onClose={closeProps}>
          <DirtyContext.Provider value={reportProps}>
            <BankForm
              key={bank.id}
              bank={bank}
              hideTitle
              lessons={bank.purpose === 'COURSE' ? detail.topicLessons : undefined}
              onDone={() => setShowProps(false)}
              onCancel={closeProps}
            />
          </DirtyContext.Provider>
        </AdminDialog>
      )}
      {preview != null && (
        <GroupPreviewDialog
          detail={detail}
          groupId={preview}
          onClose={() => setPreview(null)}
          onEdit={(id) => {
            setPreview(null)
            select({ k: 'q', id })
          }}
        />
      )}
      {bank.playbackMode === 'LOCKED' && <ForcedListeningPanel bankId={bank.id} groups={groups} />}

      <div className="grid items-start gap-4 lg:grid-cols-[240px_minmax(0,1fr)_320px]">
        <QuestionList questions={questions} groups={groups} ielts={!!bank.ielts} sel={sel} onSelect={select} onPreview={setPreview} />
        {sel.k === 'g' || sel.k === 'newG' ? (
          <GroupForm
            key={`g${sel.k === 'g' ? sel.id : nonce}`}
            bankId={bank.id}
            group={group ?? null}
            nextSortOrder={groups.length}
            groups={groups}
            ielts={!!bank.ielts}
            listening={bank.skill === 'LISTENING'}
            defaultPartId={sel.k === 'newG' ? (sel.partId ?? null) : null}
            onSaved={(id) => select({ k: 'g', id })}
            onDeleted={() => select({ k: 'newQ' })}
          />
        ) : (
          <QuestionForm
            key={`q${sel.k === 'q' ? sel.id : 'new'}.${nonce}`}
            bank={bank}
            question={question ?? null}
            groups={groups}
            elements={elements}
            nextSortOrder={nextSort}
            defaultGroupId={sel.k === 'newQ' ? (sel.groupId ?? null) : null}
            onCancel={() => select(question ? { k: 'q', id: question.id } : first ? { k: 'q', id: first.id } : { k: 'newQ' })}
            onSaved={(id) => (sel.k === 'q' ? undefined : select({ k: 'q', id }))}
            onDeleted={() => select({ k: 'newQ' })}
          />
        )}
      </div>
    </div>
  )
}

// FR-ADM-02, FR-EX-04/05: soạn bộ câu hỏi ba cột (danh sách câu, biểu mẫu, xem trước); dùng cho trang và popup.
export function BankEditorPanel({ bankId, inModal }: { bankId: string; inModal?: boolean }) {
  const q = useBank(bankId)
  if (q.isPending) return <Loading />
  if (q.isError) return <RetryError error={q.error} onRetry={() => q.refetch()} />
  return <Editor key={bankId} detail={q.data} inModal={inModal} />
}

export function BankEditorPage() {
  const { bankId = '' } = useParams()
  return <BankEditorPanel bankId={bankId} />
}
