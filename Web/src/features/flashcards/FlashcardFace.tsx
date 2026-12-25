import type { Ref } from 'react'
import type { Flashcard } from './api'

type Face = Pick<Flashcard, 'word' | 'partOfSpeech' | 'pronunciation' | 'audioUrl' | 'meaning' | 'example' | 'imageUrl'>

// Một thẻ, dùng cho màn học và xem trước ở CMS. Không có hiệu ứng lật nên không cần nhánh reduced-motion.
export function FlashcardFace({ card, flipped, onFlip, buttonRef }: { card: Face; flipped: boolean; onFlip: () => void; buttonRef?: Ref<HTMLButtonElement> }) {
  return (
    <div className="flex min-w-0 flex-col gap-3">
      <button
        ref={buttonRef}
        type="button"
        onClick={onFlip}
        aria-label={flipped ? `Lật về từ ${card.word}` : `Lật thẻ ${card.word}`}
        aria-describedby="flashcard-face"
        className="flex min-h-64 w-full min-w-0 flex-col items-center justify-center gap-3 break-words rounded-lg border-2 border-line bg-surface p-5 text-center shadow-edge-card [overflow-wrap:anywhere]"
      >
        <span id="flashcard-face" aria-live="polite" className="flex w-full min-w-0 flex-col items-center gap-3">
          {flipped ? (
            <>
              <span className="text-xl font-black text-ink">{card.meaning || 'Chưa có nghĩa'}</span>
              {card.example && <span className="text-sm font-semibold text-ink-secondary">{card.example}</span>}
              {card.imageUrl && <img src={card.imageUrl} alt="" className="max-h-48 max-w-full rounded-sm object-contain" />}
            </>
          ) : (
            <>
              <span className="text-3xl font-black text-ink">{card.word}</span>
              {card.partOfSpeech && <span className="rounded-full bg-subtle px-2.5 py-0.5 text-xs font-extrabold text-brand-strong">{card.partOfSpeech}</span>}
              {card.pronunciation && <span className="text-base font-semibold text-ink-secondary">{card.pronunciation}</span>}
            </>
          )}
        </span>
      </button>
      {!flipped && card.audioUrl && (
        <button
          type="button"
          onClick={() => void new Audio(card.audioUrl!).play()?.catch(() => {})}
          className="inline-flex min-h-11 items-center justify-center self-center rounded-sm border-2 border-line bg-surface px-4 text-sm font-extrabold text-brand-strong"
        >
          Nghe
        </button>
      )}
    </div>
  )
}
