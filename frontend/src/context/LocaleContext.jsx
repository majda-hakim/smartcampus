/* eslint-disable react/prop-types, react-refresh/only-export-components */
import { createContext, useContext, useEffect, useMemo, useState } from 'react'
import { translate } from './localeMessages'

const STORAGE_KEY = 'smartcampus-locale'

const LocaleContext = createContext(null)

function initialLocale() {
  if (typeof window === 'undefined') return 'fr'
  return window.localStorage.getItem(STORAGE_KEY) === 'ar' ? 'ar' : 'fr'
}

export function LocaleProvider({ children }) {
  const [locale, setLocale] = useState(initialLocale)
  useEffect(() => {
    document.documentElement.lang = locale
    document.documentElement.dir = locale === 'ar' ? 'rtl' : 'ltr'
    window.localStorage.setItem(STORAGE_KEY, locale)
  }, [locale])

  const value = useMemo(() => ({
    locale,
    setLocale,
    direction: locale === 'ar' ? 'rtl' : 'ltr',
    t: (key) => translate(key, locale),
  }), [locale])
  return <LocaleContext.Provider value={value}>{children}</LocaleContext.Provider>
}

export function useLocale() {
  const value = useContext(LocaleContext)
  if (!value) throw new Error('useLocale doit être utilisé à l’intérieur de <LocaleProvider>')
  return value
}
