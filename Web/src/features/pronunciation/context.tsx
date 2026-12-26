import { createContext, useContext } from 'react'
import { PRONUNCIATION } from './config'
import { WorkerPronunciationEngine, type PronunciationEngine } from './engine'
import { isPracticeSupported, isRecordingSupported, MediaRecorderRecorder, type Recorder } from './recorder'
import { ServerPronunciationEngine } from './serverEngine'

// FR-AI-05: phụ thuộc của phần luyện phát âm, tiêm qua context để test thay bằng micro và mô hình giả.
export interface PronunciationDeps {
  supported: () => boolean
  engine: () => PronunciationEngine
  recorder: () => Recorder
}

// Một engine cho cả phiên: mô hình đã tải thì mở popup từ khác không tải lại. D-242: mặc định chấm trên máy chủ.
let shared: PronunciationEngine | null = null
const sharedEngine = () =>
  (shared ??=
    PRONUNCIATION.runtime === 'browser'
      ? new WorkerPronunciationEngine(() => new Worker(new URL('./pronunciation.worker.ts', import.meta.url), { type: 'module' }))
      : new ServerPronunciationEngine())

export const browserPronunciation: PronunciationDeps = {
  // chấm trên máy chủ chỉ cần thu âm; chạy mô hình trên máy cần thêm Web Worker và WebAssembly
  supported: PRONUNCIATION.runtime === 'browser' ? isPracticeSupported : isRecordingSupported,
  engine: sharedEngine,
  recorder: () => new MediaRecorderRecorder(),
}

const PronunciationContext = createContext<PronunciationDeps>(browserPronunciation)

export const PronunciationProvider = PronunciationContext.Provider
export const usePronunciation = () => useContext(PronunciationContext)
