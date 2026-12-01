Trạng thái chung (Figma 479:11217), import từ `components/states`: `LoadingState`, `EmptyState`, `ErrorState({onRetry})`, `OfflineState({onRetry})`.
`LoadError({error,onRetry})` tự chọn Tải lỗi hay Mất mạng; `isOfflineError(e)`.
Khối nền: `StateCard({tone,cam,badge,title,hint,actions})`, lớp nút `stateBtnPrimary/stateBtnSecondary`. Ví dụ: `if (q.isPending) return <LoadingState/>; if (q.isError) return <LoadError error={q.error} onRetry={q.refetch}/>`.
