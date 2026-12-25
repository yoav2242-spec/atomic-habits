import { useEffect } from 'react'
import { HashRouter, Route, Routes } from 'react-router-dom'
import { Layout } from './components/Layout'
import { ToastProvider } from './components/ui'
import Garden from './pages/Garden'
import Session from './pages/Session'
import HabitDetail from './pages/HabitDetail'
import HabitForm from './pages/HabitForm'
import Habits from './pages/Habits'
import Identity from './pages/Identity'
import Scorecard from './pages/Scorecard'
import Settings from './pages/Settings'
import Stats from './pages/Stats'
import Recap, { YearRecap } from './pages/Recap'
import SharedRecap from './pages/SharedRecap'
import Review from './pages/Review'
import Rewards from './pages/Rewards'
import Tips from './pages/Tips'
import Today from './pages/Today'
import Workspace from './pages/Workspace'
import { startWidgetSync } from './lib/widget'

export default function App() {
  useEffect(() => startWidgetSync(), [])
  return (
    <ToastProvider>
      {/* Hash links (#/habits) work on any static host, including GitHub Pages. */}
      <HashRouter>
        <Routes>
          {/* A recap someone shared: opens on its own, without the tabs or the welcome tour. */}
          <Route path="shared/:data" element={<SharedRecap />} />
          <Route element={<Layout />}>
            <Route index element={<Today />} />
            <Route path="habits" element={<Habits />} />
            <Route path="habits/new" element={<HabitForm />} />
            <Route path="habits/:id" element={<HabitDetail />} />
            <Route path="habits/:id/edit" element={<HabitForm />} />
            <Route path="habits/:id/session" element={<Session />} />
            <Route path="stats" element={<Stats />} />
            <Route path="garden" element={<Garden />} />
            <Route path="identity" element={<Identity />} />
            <Route path="scorecard" element={<Scorecard />} />
            <Route path="settings" element={<Settings />} />
            <Route path="workspace" element={<Workspace />} />
            <Route path="tips" element={<Tips />} />
            <Route path="review" element={<Review />} />
            <Route path="recap/year/:y" element={<YearRecap />} />
            <Route path="recap/:ym" element={<Recap />} />
            <Route path="rewards" element={<Rewards />} />
          </Route>
        </Routes>
      </HashRouter>
    </ToastProvider>
  )
}
