export const Head = ({ title, sub }: { title: string; sub: string }) => (
  <header className="mb-4 flex flex-col gap-1.5">
    <h1 className="text-2xl font-black leading-[30px] text-ink lg:text-3xl lg:leading-[38px]">{title}</h1>
    <p className="font-semibold text-ink-secondary">{sub}</p>
  </header>
)
