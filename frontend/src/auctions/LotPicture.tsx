import type { ReactNode } from 'react'

const INK = '#16211c'
const BRASS = '#f4c542'
const WHITE = '#ffffff'

/** The pictures that a seller can choose from. The keys are the same as in the backend. */
const PICTURES: Record<string, { background: string; drawing: ReactNode }> = {
  bicycle: {
    background: '#bcd9d2',
    drawing: (
      <g fill="none" stroke={INK} strokeWidth="5" strokeLinecap="round" strokeLinejoin="round">
        <circle cx="56" cy="98" r="28" />
        <circle cx="146" cy="98" r="28" />
        <path d="M56 98 78 56h50L98 98H56Zm22-42 20 42 30-42 18 42" stroke="#a8321f" />
        <path d="M128 56l-5-15h15M78 56l-4-10" />
        <path d="M64 45h20" strokeWidth="7" />
        <circle cx="98" cy="98" r="6" fill={BRASS} strokeWidth="3" />
      </g>
    ),
  },
  camera: {
    background: '#e7c9b4',
    drawing: (
      <>
        <path d="M76 46l8-15h32l8 15z" fill={INK} />
        <rect x="40" y="44" width="120" height="76" rx="8" fill={INK} />
        <rect x="40" y="60" width="120" height="34" fill="#55645c" />
        <rect x="50" y="36" width="16" height="8" rx="2" fill={BRASS} />
        <circle cx="100" cy="82" r="30" fill={WHITE} />
        <circle cx="100" cy="82" r="24" fill={INK} />
        <circle cx="100" cy="82" r="13" fill="#3f7f9c" />
        <circle cx="94" cy="76" r="4" fill={WHITE} />
        <rect x="136" y="50" width="14" height="7" rx="1" fill={BRASS} />
      </>
    ),
  },
  guitar: {
    background: '#cfd4ea',
    drawing: (
      <g transform="rotate(38 100 75)">
        <rect x="94" y="-14" width="12" height="82" fill="#5b3a21" />
        <rect x="90" y="-30" width="20" height="20" rx="3" fill={INK} />
        <circle cx="100" cy="74" r="25" fill="#d08a3c" />
        <circle cx="100" cy="112" r="34" fill="#d08a3c" />
        <circle cx="100" cy="86" r="11" fill={INK} />
        <rect x="86" y="120" width="28" height="6" rx="1" fill={INK} />
        <path d="M97-12v132M103-12v132" stroke={WHITE} strokeWidth="1.2" />
      </g>
    ),
  },
  lamp: {
    background: '#3f5f73',
    drawing: (
      <>
        <path d="M112 66 78 128h100l-36-78z" fill={BRASS} opacity="0.35" />
        <path d="M62 122 52 72l52-34" fill="none" stroke={WHITE} strokeWidth="6" strokeLinejoin="round" />
        <circle cx="52" cy="72" r="6" fill={BRASS} />
        <path d="M96 34l22-10 26 26-34 18z" fill="#a8321f" />
        <rect x="38" y="120" width="48" height="9" rx="4" fill={WHITE} />
      </>
    ),
  },
  painting: {
    background: '#d9d3c4',
    drawing: (
      <>
        <rect x="34" y="22" width="132" height="106" rx="2" fill={BRASS} />
        <rect x="40" y="28" width="120" height="94" fill="#b98d1c" />
        <rect x="46" y="34" width="108" height="82" fill="#a9d3e2" />
        <circle cx="124" cy="56" r="11" fill="#ff9466" />
        <path d="M46 92l30-32 24 26 18-16 36 30v16H46z" fill="#2f7a5b" />
        <path d="M46 104c30-14 60 8 108-6v18H46z" fill="#12382e" />
      </>
    ),
  },
  typewriter: {
    background: '#efd9a0',
    drawing: (
      <>
        <rect x="68" y="16" width="64" height="48" fill={WHITE} />
        <path d="M76 28h36M76 37h46M76 46h28" stroke="#8b978f" strokeWidth="3" />
        <rect x="44" y="54" width="112" height="14" rx="7" fill={INK} />
        <circle cx="40" cy="61" r="7" fill="#a8321f" />
        <path d="M54 68h92l18 54H36z" fill="#2f7a5b" />
        {[0, 1, 2].map((row) =>
          [0, 1, 2, 3, 4, 5].map((key) => (
            <circle key={`${row}-${key}`} cx={64 + key * 14.4 - (row - 1) * 2} cy={82 + row * 12} r="4.4" fill={WHITE} />
          )),
        )}
      </>
    ),
  },
  vase: {
    background: '#e3bfc6',
    drawing: (
      <>
        <path d="M100 56V18M100 44C88 40 82 30 82 20M100 40c12-4 18-12 20-24" fill="none" stroke="#2f7a5b" strokeWidth="4" />
        <circle cx="100" cy="17" r="9" fill="#a8321f" />
        <circle cx="81" cy="19" r="7" fill={BRASS} />
        <circle cx="121" cy="15" r="7" fill={WHITE} />
        <path d="M86 54h28l-4 14c22 10 26 40 4 62H86C64 108 68 78 90 68z" fill="#2c5d8a" />
        <path d="M73 92q13 10 27 0t27 0" fill="none" stroke={WHITE} strokeWidth="5" />
        <path d="M76 108q12 9 24 0t24 0" fill="none" stroke={BRASS} strokeWidth="4" />
      </>
    ),
  },
  watch: {
    background: '#c5d1c0',
    drawing: (
      <>
        <path d="M80 8h40l-4 36H84zM84 106h32l4 36H80z" fill="#7a4a2a" />
        <rect x="136" y="70" width="10" height="10" rx="2" fill={BRASS} />
        <circle cx="100" cy="75" r="38" fill={BRASS} />
        <circle cx="100" cy="75" r="31" fill={WHITE} />
        <path d="M100 48v6M100 96v6M73 75h6M121 75h6" stroke={INK} strokeWidth="3" />
        <path d="M100 75V57M100 75l14 9" stroke={INK} strokeWidth="4" strokeLinecap="round" />
        <circle cx="100" cy="75" r="3.5" fill="#a8321f" />
      </>
    ),
  },
}

export const PICTURE_KEYS = Object.keys(PICTURES)

export function LotPicture({ imageKey, className = '' }: { imageKey: string; className?: string }) {
  const picture = PICTURES[imageKey]
  return (
    <svg
      viewBox="0 0 200 150"
      preserveAspectRatio="xMidYMid slice"
      aria-hidden="true"
      className={className}
      style={{ background: picture?.background ?? '#cbd3cb' }}
    >
      {picture?.drawing}
    </svg>
  )
}
