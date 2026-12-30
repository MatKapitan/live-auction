import type { RouteObject } from 'react-router'
import { Layout } from './layout/Layout'
import { AuctionListPage } from './pages/AuctionListPage'
import { AuctionRoomPage } from './pages/AuctionRoomPage'
import { CreateAuctionPage } from './pages/CreateAuctionPage'
import { LoginPage } from './pages/LoginPage'
import { MyBidsPage } from './pages/MyBidsPage'
import { NotFoundPage } from './pages/NotFoundPage'

export const routes: RouteObject[] = [
  {
    element: <Layout />,
    children: [
      { index: true, element: <AuctionListPage /> },
      { path: 'auctions/:id', element: <AuctionRoomPage /> },
      { path: 'sell', element: <CreateAuctionPage /> },
      { path: 'my-bids', element: <MyBidsPage /> },
      { path: 'login', element: <LoginPage /> },
      { path: '*', element: <NotFoundPage thing="page" /> },
    ],
  },
]
