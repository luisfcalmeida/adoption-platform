import type { RouteObject } from 'react-router'
import { Layout } from './components/Layout'
import { Loading } from './components/Status'
import { HomePage } from './pages/HomePage'
import { AnimalPage, animalLoader } from './pages/AnimalPage'
import { NotFoundPage } from './pages/NotFoundPage'
import { AssociationArea } from './association/AssociationArea'
import { AssociationHome } from './association/AssociationHome'
import { SignInPage } from './association/SignInPage'
import { AccountPage } from './association/AccountPage'
import { AnimalsPage } from './association/AnimalsPage'
import { AnimalFormPage } from './association/AnimalFormPage'
import { ApplicationsPage } from './association/ApplicationsPage'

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
      {
        // The associations' area: full access needed, except for the sign-in page itself.
        path: 'association',
        element: <AssociationArea />,
        children: [
          { index: true, element: <AssociationHome /> },
          { path: 'sign-in', element: <SignInPage /> },
          { path: 'account', element: <AccountPage /> },
          { path: 'animals', element: <AnimalsPage /> },
          { path: 'animals/:id', element: <AnimalFormPage /> },
          { path: 'applications', element: <ApplicationsPage /> },
        ],
      },
      { path: '*', element: <NotFoundPage /> },
    ],
  },
]
