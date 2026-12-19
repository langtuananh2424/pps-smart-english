import { createContext, useContext } from 'react'
import { WorkerPronunciationEngine, type PronunciationEngine } from './engine'
import { isPracticeSupported, MediaRecorderRecorder, type Recorder } from './recorder'

// FR-AI-05: phụ thuộc của phần luyện phát âm, tiêm qua context để test thay bằng micro và mô hình giả.
export interface PronunciationDeps {
  supported: () => boolean
  engine: () => PronunciationEngine
  recorder: () => Recorder
}

// Một engine cho cả phiên: mô hình đã tải thì mở popup từ khác không tải lại.
let shared: PronunciationEngine | null = null
const sharedEngine = () =>
  (shared ??= new WorkerPronunciationEngine(() => new Worker(new URL('./pronunciation.worker.ts', import.meta.url), { type: 'module' })))

export const browserPronunciation: PronunciationDeps = {
  supported: isPracticeSupported,
  engine: sharedEngine,
  recorder: () => new MediaRecorderRecorder(),
}

const PronunciationContext = createContext<PronunciationDeps>(browserPronunciation)

export const PronunciationProvider = PronunciationContext.Provider
export const usePronunciation = () => useContext(PronunciationContext)
