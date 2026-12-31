// Runs before the page is drawn, so that dark mode never flashes white. A file of its own, because the
// content security policy allows no inline scripts. src/components/theme.ts stores the choice.
(() => {
  const system = matchMedia('(prefers-color-scheme: dark)')
  function apply() {
    let saved = null
    try {
      saved = localStorage.getItem('civicfix-theme')
    } catch {
      // Storage is blocked: follow the system.
    }
    const theme = saved === 'light' || saved === 'dark' ? saved : system.matches ? 'dark' : 'light'
    document.documentElement.dataset.theme = theme
    document.querySelector('meta[name="theme-color"]')?.setAttribute('content', theme === 'dark' ? '#161e2a' : '#ffffff')
  }
  apply()
  system.addEventListener('change', apply)
  addEventListener('civicfix-theme', apply)

  // These two pages show a map at once, so the connection for its pictures starts with the page.
  if (location.pathname === '/' || location.pathname === '/map') {
    const link = document.createElement('link')
    link.rel = 'preconnect'
    link.href = 'https://tile.openstreetmap.org'
    document.head.append(link)
  }
})()
