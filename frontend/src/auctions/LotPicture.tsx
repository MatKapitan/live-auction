import { PICTURES } from './pictures'

export function LotPicture({ imageKey, className = '' }: { imageKey: string; className?: string }) {
  const picture = PICTURES[imageKey]
  return (
    <svg
      viewBox="0 0 200 150"
      aria-hidden="true"
      className={className}
      style={{ background: picture?.background ?? '#cbd3cb' }}
    >
      {picture?.drawing}
    </svg>
  )
}
