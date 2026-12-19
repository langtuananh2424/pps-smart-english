import * as ort from 'onnxruntime-web/wasm'
import wasmUrl from 'onnxruntime-web/ort-wasm-simd-threaded.wasm?url'
import { PRONUNCIATION } from './config'
import type { WorkerRequest, WorkerResponse } from './protocol'
import { createScorer, handleWorkerMessage, type AcousticModel } from './scorer'
import { parseVocab } from './vocab'

// FR-AI-05, D-239: chạy mô hình âm vị trong Web Worker, onnxruntime-web một luồng nên không cần header COOP/COEP
// (bật cách ly cross-origin có thể làm hỏng YouTube nhúng trong bài học).
ort.env.wasm.numThreads = 1
// Chỉ rõ đường dẫn file .wasm do Vite phát hành, không để onnxruntime tự đoán theo vị trí chunk.
ort.env.wasm.wasmPaths = { wasm: wasmUrl }

const absolute = (url: string) => new URL(url, location.href).href

// Cache API giữ mô hình qua các lần mở trang (file lớn, tải một lần). Không có Cache API thì tải thẳng.
async function openCache(): Promise<Cache | null> {
  if (typeof caches === 'undefined') return null
  try {
    // Bỏ bản cache của mô hình cũ khi đổi tên phiên bản.
    for (const name of await caches.keys()) {
      if (name.startsWith(PRONUNCIATION.cachePrefix) && name !== PRONUNCIATION.cacheName) await caches.delete(name)
    }
    return await caches.open(PRONUNCIATION.cacheName)
  } catch {
    return null // chế độ riêng tư của vài trình duyệt chặn Cache API
  }
}

async function fetchCached(cache: Cache | null, url: string): Promise<Response> {
  const hit = await cache?.match(url)
  if (hit) return hit
  const res = await fetch(url)
  // nginx trả index.html (200) cho đường dẫn không có file: coi như chưa có mô hình.
  if (!res.ok || res.headers.get('content-type')?.includes('text/html')) throw new Error(`không tải được ${url}`)
  if (cache) await cache.put(url, res.clone()).catch(() => undefined)
  return res
}

// Dùng chung một lần mở cache cho cả mô hình và vocab; tải hỏng thì xóa mục cache để lần sau tải lại.
let cacheP: Promise<Cache | null> | null = null
const cache = () => (cacheP ??= openCache())

async function load<T>(url: string, read: (res: Response) => Promise<T>): Promise<T> {
  const c = await cache()
  try {
    return await read(await fetchCached(c, url))
  } catch (e) {
    await c?.delete(url).catch(() => false)
    throw e
  }
}

const scorer = createScorer({
  loadVocab: () => load(absolute(PRONUNCIATION.vocabUrl), async (res) => parseVocab(await res.json())),
  loadModel: () =>
    load(absolute(PRONUNCIATION.modelUrl), async (res): Promise<AcousticModel> => {
      const session = await ort.InferenceSession.create(new Uint8Array(await res.arrayBuffer()), { executionProviders: ['wasm'] })
      const input = session.inputNames[0]
      const output = session.outputNames[0]
      return {
        async run(audio) {
          const out = await session.run({ [input]: new ort.Tensor('float32', audio, [1, audio.length]) })
          const logits = out[output]
          return { data: logits.data as Float32Array, dims: logits.dims }
        },
      }
    }),
})

// Kiểu của self trong tsconfig là Window (lib DOM); chỉ dùng hai thành viên có ở cả worker.
const scope = self as unknown as {
  postMessage(m: WorkerResponse): void
  onmessage: ((e: MessageEvent<WorkerRequest>) => void) | null
}
scope.onmessage = (e) => void handleWorkerMessage(scorer, e.data, (m) => scope.postMessage(m))
