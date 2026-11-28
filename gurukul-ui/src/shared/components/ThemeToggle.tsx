import { useTheme } from '../theme/ThemeProvider'

export function ThemeToggle() {
  const { theme, toggleTheme } = useTheme()

  return (
    <button
      type="button"
      onClick={toggleTheme}
      aria-label="Toggle color theme"
      className="inline-flex items-center gap-2 rounded-lg border border-outline-variant/70 bg-surface-lowest px-3 py-1.5 text-xs font-semibold text-ink-muted hover:text-ink hover:bg-surface-container transition-colors duration-120 cursor-pointer"
    >
      <span>{theme === 'light' ? '🌙' : '☀️'}</span>
      <span>{theme === 'light' ? 'Dark' : 'Light'}</span>
    </button>
  )
}
