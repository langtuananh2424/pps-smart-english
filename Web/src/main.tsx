import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import App from './App'
import '@fontsource-variable/nunito'
import './index.css'
import { applyUiSettingsToDom, settingsStore } from './features/settings/settingsStore'

applyUiSettingsToDom(settingsStore.getSnapshot())

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <App />
  </StrictMode>,
)
