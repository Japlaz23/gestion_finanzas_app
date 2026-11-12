import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { Toaster } from 'sileo'
import App from './App'
import './styles.css'
import 'sileo/styles.css'

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <Toaster position="top-right" theme="system" />
    <App />
  </StrictMode>,
)
