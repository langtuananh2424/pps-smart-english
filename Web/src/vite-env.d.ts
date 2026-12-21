/// <reference types="vite/client" />

// Biến build-time của web (Vite chỉ lộ biến VITE_*). Để trống thì dùng mặc định trong code.
interface ImportMetaEnv {
  readonly VITE_PRONUNCIATION_MODEL_URL?: string
  readonly VITE_PRONUNCIATION_VOCAB_URL?: string
  readonly VITE_PRONUNCIATION_RUNTIME?: 'server' | 'browser'
}
