/// <reference types="vitest/config" />
import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

export default defineConfig({
  plugins: [react()],
  envDir: '..', // dùng .env gốc repo; Vite chỉ lộ biến VITE_*
  // FR-AI-05: worker chấm phát âm là module (onnxruntime-web là ESM, có import động) nên phải build dạng es.
  worker: { format: 'es' },
  // onnxruntime-web tự tìm file .wasm theo import.meta.url; tiền đóng gói của Vite dev làm sai đường dẫn đó.
  optimizeDeps: { exclude: ['onnxruntime-web'] },
  server: {
    port: 5173,
    proxy: { '/api': process.env.VITE_API_TARGET ?? 'http://localhost:8080' },
  },
  test: {
    globals: true,
    environment: 'jsdom',
    setupFiles: ['./src/setupTests.ts'],
    exclude: ['e2e/**', 'node_modules/**'],
  },
})
