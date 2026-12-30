import { Link } from 'react-router'
import { Notice } from '../layout/Notice'

export function NotFoundPage({ thing }: { thing: 'page' | 'auction' }) {
  return (
    <Notice title={`This ${thing} does not exist`}>
      <Link to="/" className="font-semibold underline">
        See the open auctions
      </Link>
    </Notice>
  )
}
