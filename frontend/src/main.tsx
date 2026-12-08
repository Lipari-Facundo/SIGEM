import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import './styles/tokens.css'
import './index.css'
import './components/ui/ui.css'
import App from './App'
import { iniciarTablasApilables } from './utils/tablasApilables'

iniciarTablasApilables()

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <App />
  </StrictMode>,
)