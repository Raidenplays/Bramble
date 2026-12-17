// Runs inside Google Messages for web. It tells the app which screen is up and who the chat is with, and presses the
// page's own buttons when you press the app's. It never reads the text of a message, and nothing leaves the phone.
(() => {
  const $ = (s) => document.querySelector(s)
  let last = "", due = 0, port = null
  const screen = () => {
    const p = location.pathname
    if ($("mw-main-landing") || /\/web\/(welcome|signin)?$/.test(p)) return "signin"
    if ($("mw-pair-container, mw-authentication-container") || /\/web\/authentication/.test(p)) return "pairing"
    if (/\/conversations\/new/.test(p)) return "new"
    if (/\/conversations\/[^/]+/.test(p)) return "chat"
    if (/\/conversations/.test(p)) return "list"
    return "other"
  }
  const quote = (s) => JSON.stringify(s.replace(/\s+/g, " ").trim())
  const names = () => {
    const title = $("[data-e2e-header-title]")?.textContent ?? ""
    let theirs = title
    for (const m of document.querySelectorAll("mws-message-wrapper")) {
      const mine = m.classList.contains("outgoing")
      // In a group the page names the person itself, on the first of their messages.
      const own = m.querySelector(".participant-display-name")?.textContent
      theirs = mine ? title : own || theirs
      const who = quote(mine ? "Me" : theirs)
      if (m.style.getPropertyValue("--who") !== who) m.style.setProperty("--who", who)
    }
    return title
  }
  const tell = () => {
    due = 0
    const s = screen(); document.documentElement.dataset.bramble = s
    const title = s === "chat" ? names() : ""
    const now = JSON.stringify({ screen: s, title: title.trim(), canSend: !!$("[data-e2e-send-text-button]:not([disabled])") })
    if (now !== last && port) { last = now; port.postMessage(JSON.parse(now)) }
  }
  const soon = () => { if (!due) due = setTimeout(tell, 100) }
  const press = (s) => { const b = $(s); if (b) b.click(); return !!b }
  const listen = () => {
    try { port = browser.runtime.connectNative("messenger") } catch (e) { return }
    port.onDisconnect.addListener(() => { port = null; last = ""; setTimeout(listen, 2000) })
    port.onMessage.addListener((m) => {
      if (m.press === "send") press("[data-e2e-send-text-button]")
      else if (m.press === "more") press("[data-e2e-conversation-menu-button]") || press("mw-main-nav-toolbar button, mw-main-nav header button")
      else if (m.press === "new") press('a[href*="conversations/new"]') || location.assign("/web/conversations/new")
      else if (m.press === "people") press("[data-e2e-details-button]") || press("[data-e2e-conversation-menu-button]")
    })
    tell()
  }
  new MutationObserver(soon).observe(document, { childList: true, subtree: true, attributes: true, attributeFilter: ["disabled"] })
  addEventListener("popstate", soon)
  listen()
})()
