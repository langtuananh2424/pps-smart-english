// FR-AI-05: cấu hình chấm phát âm trên máy. File mô hình lớn nên đặt được URL riêng lúc build (CDN, MinIO...).
export const PRONUNCIATION = {
  modelUrl: import.meta.env.VITE_PRONUNCIATION_MODEL_URL || '/models/pronunciation/model.onnx',
  vocabUrl: import.meta.env.VITE_PRONUNCIATION_VOCAB_URL || '/models/pronunciation/vocab.json',
  /** Một từ chỉ vài giây; thu quá thì tự dừng. */
  maxRecordMs: 3000,
  /** wav2vec2 học ở 16 kHz một kênh. */
  sampleRate: 16000,
  /** Ngắn hơn mức này sau khi cắt lặng thì coi như chưa nói. */
  minSpeechMs: 150,
  /** Đổi tên khi đổi mô hình để trình duyệt bỏ bản cũ trong Cache API. */
  cacheName: 'pps-pronunciation-v1',
  cachePrefix: 'pps-pronunciation-',
} as const
