import { useEffect, useImperativeHandle, useRef, useState, type Ref } from 'react'
import { loadYouTubeApi, type YtPlayer } from '../../../../lectures/youtube'
import type { GroupView } from '../types'

export interface MarkPlayerApi {
  now(): number | null // giây đang phát; null khi player chưa sẵn sàng
  previewTo(at: number): void // phát từ 3 giây trước mốc rồi dừng đúng mốc
}

const LEAD = 3

// D-247: video của nhóm trong form câu Clip phản xạ, có thanh điều khiển để người soạn tìm chỗ dừng (video tải lên dùng link ký có hạn).
export function ClipMarkPlayer({ group, apiRef }: { group: GroupView; apiRef: Ref<MarkPlayerApi> }) {
  const video = useRef<HTMLVideoElement>(null)
  const host = useRef<HTMLDivElement>(null)
  const yt = useRef<YtPlayer | null>(null)
  const stopAt = useRef<number | null>(null)
  const [failed, setFailed] = useState(false)
  const youtubeId = group.videoUrl ? null : group.videoYoutubeId

  useEffect(() => {
    if (!youtubeId || !host.current) return
    let dead = false
    const mount = document.createElement('div')
    host.current.replaceChildren(mount)
    loadYouTubeApi()
      .then((YT) => {
        if (dead) return
        yt.current = new YT.Player(mount, {
          host: 'https://www.youtube-nocookie.com', videoId: youtubeId, playerVars: { rel: 0, playsinline: 1, controls: 1 },
          events: { onStateChange: () => {}, onError: () => setFailed(true) },
        })
      })
      .catch(() => setFailed(true))
    const poll = setInterval(() => {
      const p = yt.current
      if (p && stopAt.current != null && p.getCurrentTime() >= stopAt.current - 0.05) { stopAt.current = null; p.pauseVideo() }
    }, 100)
    return () => { dead = true; clearInterval(poll); yt.current?.destroy(); yt.current = null }
  }, [youtubeId])

  useImperativeHandle(apiRef, () => ({
    now: () => {
      if (video.current) return video.current.currentTime
      return yt.current ? yt.current.getCurrentTime() : null
    },
    previewTo: (at) => {
      stopAt.current = at
      const from = Math.max(0, at - LEAD)
      if (video.current) { video.current.currentTime = from; void Promise.resolve(video.current.play()).catch(() => {}) }
      else if (yt.current) { yt.current.seekTo(from, true); yt.current.playVideo() }
    },
  }), [])

  if (failed) return <p role="alert" className="text-sm font-bold text-danger-fg">Không phát được video của bài. Hãy kiểm tra video ở form bài.</p>
  if (group.videoUrl)
    return (
      <video
        ref={video} aria-label="Video của bài" src={group.videoUrl} controls playsInline onError={() => setFailed(true)}
        onTimeUpdate={() => { const v = video.current; if (v && stopAt.current != null && v.currentTime >= stopAt.current - 0.05) { stopAt.current = null; v.pause() } }}
        className="aspect-video w-full rounded-[8px] bg-ink"
      />
    )
  if (youtubeId) return <div ref={host} aria-label="Video của bài" className="aspect-video w-full overflow-hidden rounded-[8px] bg-ink [&>*]:size-full" />
  return null
}
