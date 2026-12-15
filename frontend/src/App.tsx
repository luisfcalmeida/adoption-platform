import type { RouteObject } from 'react-router'
import { Layout } from './components/Layout'
import { Loading } from './components/Status'
import { HomePage } from './pages/HomePage'
import { AnimalPage, animalLoader } from './pages/AnimalPage'
import { NotFoundPage } from './pages/NotFoundPage'

/** The app's pages. Keep in step with FrontendController and SecurityConfig, which serve them. */
export const routes: RouteObject[] = [
  {
    element: <Layout />,
    children: [
      { index: true, element: <HomePage /> },
      {
        path: 'animals/:id',
        element: <AnimalPage />,
        // The animal loads before the page changes, so the photo can fly from the card into the profile.
        loader: animalLoader,
        hydrateFallbackElement: <div className="wrap page-top"><Loading what="the animal" /></div>,
      },
      { path: '*', element: <NotFoundPage /> },
    ],
  },
]
