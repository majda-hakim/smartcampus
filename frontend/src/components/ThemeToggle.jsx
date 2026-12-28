/* eslint-disable react/prop-types -- pas de paquet prop-types dans le projet */
/** Bouton clair / sombre de l'en-tête global (classe par défaut : sh-hicon, voir index.css). */
import { useTheme } from '../context/ThemeContext'
import { useLocale } from '../context/LocaleContext'

const svgProps = { width: 18, height: 18, viewBox: '0 0 24 24', fill: 'none', stroke: 'currentColor',
  strokeWidth: 2, strokeLinecap: 'round', strokeLinejoin: 'round', 'aria-hidden': true }

const Sun = () => (
  <svg {...svgProps}><circle cx="12" cy="12" r="4"/><path d="M12 2v2M12 20v2M4.93 4.93l1.41 1.41M17.66 17.66l1.41 1.41M2 12h2M20 12h2M6.34 17.66l-1.41 1.41M19.07 4.93l-1.41 1.41"/></svg>
)
const Moon = () => (
  <svg {...svgProps}><path d="M12 3a6 6 0 0 0 9 9 9 9 0 1 1-9-9Z"/></svg>
)

export default function ThemeToggle({ className = 'sh-hicon', showLabel = false }) {
  const { isDark, toggleTheme } = useTheme()
  const { t } = useLocale()
  const label = isDark ? t('themeLight') : t('themeDark')
  return (
    <button type="button" className={className} onClick={toggleTheme} aria-label={label} title={label}>
      {isDark ? <Sun /> : <Moon />}
      {showLabel && <span>{isDark ? 'Thème clair' : 'Thème sombre'}</span>}
    </button>
  )
}
