// Runs inside Google Messages for web, which stays out of sight and does the connecting. This reads what the page shows and
// hands it to BRM's own screens, and does in the page what you do in BRM. What it reads goes to the app on this phone and
// nowhere else.
(() => {
  const $ = (s, e = document) => e.querySelector(s), $$ = (s, e = document) => [...e.querySelectorAll(s)]
  let port = null, due = 0, sent = {}
  const said = {}, SMALL = 96

  // ---- what the page says
  /** Text as it reads: pictures of emoji count as the emoji, and words meant only for screen readers don't. */
  const words = (e, skip = "") => {
    if (!e) return ""
    let out = ""
    const walk = (n) => {
      if (n.nodeType === 3) { out += n.data; return }
      if (n.nodeType !== 1) return
      if (skip && n.matches(skip)) return
      if (n.tagName === "IMG") { out += n.alt || ""; return }
      if (n.tagName === "BR") { out += "\n"; return }
      if (n.tagName === "SVG" || n.tagName === "svg" || n.tagName === "STYLE") return
      n.childNodes.forEach(walk)
    }
    walk(e); return out.replace(/\u00a0/g, " ").replace(/[ \t]+/g, " ").trim()
  }
  const line = (e, skip) => words(e, skip).replace(/\s+/g, " ")
  const idOf = (a) => decodeURIComponent((a?.getAttribute("href") ?? "").split(/[?#]/)[0].split("/conversations/")[1] ?? "")
  const here = () => decodeURIComponent(location.pathname.split("/conversations/")[1] ?? "").replace(/\/.*/, "")

  const screen = () => {
    const p = location.pathname
    if ($("mw-main-landing, mw-welcome-page-container") || /\/(welcome|signin)\/?$/.test(p) || /\/web\/?$/.test(p)) return "signin"
    if ($("mw-pair-container, mw-authentication-container, mw-messages-setup") || /\/(authentication|pair|messagesSetup|postSignIn|onboarding)\/?$/.test(p)) return "pairing"
    // The address says "conversations" before the page knows whether it's linked, so wait for something to show it is.
    if (/\/conversations\/new/.test(p)) return $("mw-new-conversation-container") ? "new" : "wait"
    if (/\/conversations\/[^/]+/.test(p)) return $("[data-e2e-conversation-container], mw-conversation-container, mws-messages-list") ? "chat" : "wait"
    if (/\/conversations\/?$/.test(p)) return $("mws-conversations-list, [data-e2e-conversations-list]") ? "list" : "wait"
    if (/unableToConnect|updatePhone|browserUnsupported/.test(p)) return "trouble"
    return "other"
  }

  // Pictures. The page draws faces on canvases and messages' pictures as images, so each gets a name the app can ask for it by.
  const shots = new Map(), names = new WeakMap(); let count = 0
  const nameOf = (e, mark) => {
    const old = names.get(e); if (old && old.mark === mark) return old.id
    const id = "p" + ++count; names.set(e, { id, mark }); shots.set(id, new WeakRef(e)); return id
  }
  const face = (e) => {
    const c = $("canvas.canvas-avatar, canvas", e) ?? $("img", e)
    if (!c || !(c.width || c.naturalWidth)) return ""
    return nameOf(c, c.src ?? c.width + "x" + c.height)
  }
  const small = (e, side) => {
    const w = e.naturalWidth || e.width, h = e.naturalHeight || e.height; if (!w || !h) return ""
    const k = Math.min(1, side / Math.max(w, h)), c = document.createElement("canvas")
    c.width = Math.max(1, Math.round(w * k)); c.height = Math.max(1, Math.round(h * k))
    try { c.getContext("2d").drawImage(e, 0, 0, c.width, c.height); return c.toDataURL(side > SMALL ? "image/jpeg" : "image/png", .88).split(",")[1] ?? "" } catch (x) { return "" }
  }

  const chats = () => $$("mws-conversation-list-item").map((i) => {
    const a = $("a[data-e2e-conversation], a", i); if (!a) return null
    return {
      id: idOf(a), name: line($("[data-e2e-conversation-name], .conversation-name", i)), last: line($("[data-e2e-conversation-snippet], .snippet-text", i)),
      time: line($("mws-relative-timestamp, .snippet-timestamp", i), ".weekday-aria-label, .offscreen"), unread: a.getAttribute("data-e2e-is-unread") === "true",
      muted: a.getAttribute("data-e2e-is-muted") === "true", face: face($(".avatar-container", i) ?? i)
    }
  }).filter((c) => c && c.id)

  const QUOTED = "[data-e2e-replied-to-message-content], .replied-to-message-outer-container"
  const own = (m, s) => $$(s, m).filter((e) => !e.closest(QUOTED) || e.matches(QUOTED))
  const part = (p) => {
    const tag = p.tagName.toLowerCase()
    if (tag === "mws-image-message-part") { const i = $("img[data-e2e-message-image], img.image-msg", p) ?? $("canvas", p); return { kind: "picture", pic: i && (i.naturalWidth || i.width) ? nameOf(i, i.src ?? "") : "", text: "" } }
    if (tag === "mws-text-message-part") {
      const t = $(".text-msg", p), l = $("[data-e2e-link-preview]", p)
      return { kind: "text", text: [line($(".msg-mms-subject", p)), words(t ?? $("[data-e2e-message-content]", p), "mws-link-preview-decorator [data-e2e-link-preview]")].filter(Boolean).join("\n"),
        note: l ? [line($("[data-e2e-link-preview-title]", l)), line($("[data-e2e-link-preview-domain]", l))].filter(Boolean).join("\n") : "" }
    }
    const kind = /video/.test(tag) ? "video" : /audio/.test(tag) ? "audio" : /vcard/.test(tag) ? "contact" : /file/.test(tag) ? "file" : "other"
    return { kind, text: line(p, ".msg-actions-menu, .unsupported-video-info, mws-message-actions, button").slice(0, 400) }
  }
  const PARTS = "mws-text-message-part, mws-image-message-part, mws-video-message-part, mws-audio-message-part, mws-file-message-part, mws-vcard-message-part, mws-rich-card-message-part, mws-awaiting-download-part"
  const messages = () => {
    let who = "", out = []
    for (const m of $$("mws-message-wrapper, mws-tombstone-message-wrapper, [data-e2e-unread-divider]")) {
      if (m.matches("[data-e2e-unread-divider]")) continue
      if (m.tagName === "MWS-TOMBSTONE-MESSAGE-WRAPPER") { const t = line(m); if (t) out.push({ id: "t" + (m.getAttribute("msg-id") ?? t), kind: "line", text: t }); continue }
      const core = $("[data-e2e-message-wrapper-core]", m), mine = core ? core.getAttribute("data-e2e-message-outgoing") === "true" : m.classList.contains("outgoing")
      // In a group the page names someone on the first of their messages in a row.
      const named = line($(".participant-display-name-text, .participant-display-name", m)); if (mine) who = ""; else if (named || core?.classList.contains("first-msg-in-bundle")) who = named
      const q = $(QUOTED, m)
      out.push({
        id: m.getAttribute("msg-id") ?? core?.getAttribute("data-e2e-message-id") ?? String(out.length), kind: "message", mine, who,
        parts: own(m, PARTS).filter((p) => !p.parentElement.closest(PARTS)).map(part), quote: q ? line(q).slice(0, 200) : "",
        time: line($("mws-absolute-timestamp", m) ?? $("mws-relative-timestamp", m), ".weekday-aria-label"), face: mine ? "" : face($("mws-avatar", m) ?? document.createElement("i")),
        state: !mine ? "" : $("[data-e2e-read-status-icon], .read-icon", m) ? "read" : $("[data-e2e-delivered-status-icon], .delivered-icon", m) ? "delivered"
          : $(".failed, .resend, .failure-status-row", m) ? "failed" : $("[data-e2e-sending-status-icon], .sending-icon", m) ? "sending" : "sent",
        edited: !!$("[data-e2e-edited-badge]", m), likes: $$("[data-e2e-reaction-emoji], .msg-reactions-badge", m).map((r) => line(r)).filter(Boolean).join(" ")
      })
    }
    return out
  }
  const box = () => $("[data-e2e-message-input-box]")
  const chat = () => ({
    id: here(), title: line($("[data-e2e-conversation-header] .title-name, [data-e2e-header-title]")), messages: messages(), typing: !!$("[data-e2e-typing-indicators]"),
    closed: box() ? "" : line($("[data-e2e-compose-readonly]")), hint: box()?.getAttribute("placeholder") ?? "", files: $$("[data-e2e-attachment-item]").length, ready: !!box()
  })
  const people = () => ({
    rows: $$("[data-e2e-contact-row]").slice(0, 60).map((r) => ({ name: line($("[data-e2e-contact-name], .info-name", r), ".international-warning"), number: line($("[data-e2e-contact-number]", r)), on: r.getAttribute("aria-checked") === "true", face: face($("mws-avatar", r) ?? r) })),
    to: line($("[data-e2e-send-to-button]")), group: !!$("[data-e2e-start-group-chat-button]"), next: !!$("[data-e2e-next-button]:not([disabled])"), naming: !!$("[data-e2e-group-name-input]"),
    picked: $$("[data-e2e-input-contact] mat-chip-option, .contact-chip").map((c) => line(c, "mws-icon, button")).filter(Boolean), none: !!$("[data-e2e-no-contacts-found]")
  })
  const question = () => {
    const d = $("mws-dialog"); if (!d) return null
    const yes = $("[data-e2e-action-button-confirm]", d), no = $("[data-e2e-action-button-cancel]", d)
    return yes || no ? { title: line($(".title", d)), text: words($(".content", d)), yes: line(yes), no: line(no) } : null
  }

  // ---- telling the app. Each thing is sent only when it's different from last time.
  const tell = (what, v) => { const s = JSON.stringify(v); if (!port || sent[what] === s) return; sent[what] = s; port.postMessage({ [what]: v }) }
  const look = () => {
    due = 0; if (!document.documentElement) return soon()
    const s = screen(); document.documentElement.dataset.bramble = s
    // "Remember this computer" is what keeps the link once the page closes, so the answer is always yes.
    const keep = $("[data-e2e-remember-this-computer-confirm]"); if (keep && !said.keep) { said.keep = true; keep.click() }
    if (s === "list" || s === "chat" || s === "new") { if (!said.stay) { said.stay = true; navigator.storage?.persist?.().catch(() => {}) } }
    let why = ""; if (s === "signin") try { why = sessionStorage.getItem("latest_signout_reason") ?? "" } catch (x) {}
    tell("screen", { name: s, why, account: s === "signin" ? line($(".profile .email, .profile")) : "" })
    tell("question", question() ?? {})
    const l = chats(); if (l.length || s === "list" && $("[data-e2e-conversation-list-zero-state]")) tell("chats", l)
    if (s === "chat") tell("chat", chat()); else delete sent.chat
    if (s === "new") tell("people", people()); else delete sent.people
  }
  const soon = () => { if (!due) due = setTimeout(look, 120) }

  // ---- doing what the app asks
  const wait = (ms) => new Promise((r) => setTimeout(r, ms))
  const until = async (f, ms = 8000) => { for (const end = Date.now() + ms; Date.now() < end; await wait(60)) { const v = f(); if (v) return v } return null }
  const press = (s) => { const b = $(s); if (b) b.click(); return !!b }
  const W = window.wrappedJSObject ?? window, into = (o) => typeof cloneInto === "function" ? cloneInto(o, window, { wrapReflectors: true }) : o
  const fill = (e, text) => {
    e.focus()
    if ("value" in e) { Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, "value").set.call(e, text); e.dispatchEvent(new InputEvent("input", { bubbles: true })); return }
    const s = getSelection(), r = document.createRange(); r.selectNodeContents(e); s.removeAllRanges(); s.addRange(r)
    let ok = false; try { ok = document.execCommand(text ? "insertText" : "delete", false, text) } catch (x) {}
    if (!ok || words(e).replace(/\s/g, "") !== text.replace(/\s/g, "")) { e.textContent = text; e.dispatchEvent(new InputEvent("input", { bubbles: true })) }
  }
  const open = async (id) => {
    if (here() === id && screen() === "chat") return true
    const find = () => $$("mws-conversation-list-item a").find((a) => idOf(a) === id)
    if (!find()) { press("[data-e2e-header-back-button]"); await until(find, 2500) }
    const a = find(); if (a) a.click(); else location.assign(location.pathname.split("/conversations")[0] + "/conversations/" + encodeURIComponent(id))
    return !!await until(() => here() === id && $("mws-message-wrapper, [data-e2e-message-input-box], [data-e2e-compose-readonly]"))
  }
  const files = {}
  const jobs = {
    async open(m) { await open(m.id) },
    async send(m) {
      let ok = false
      if (await open(m.id)) {
        const b = await until(box, 4000)
        if (b) {
          if (m.text) fill(b, m.text)
          // Sending waits for attachments to finish going up, so this can take a while.
          const go = await until(() => $("[data-e2e-send-text-button]:not([disabled])"), m.files ? 60000 : 5000)
          if (go) { go.click(); ok = !!await until(() => !words(box()) && !$("[data-e2e-attachment-item]"), m.files ? 60000 : 5000) }
          if (!ok && m.text && box()) fill(box(), "")
        }
      }
      port?.postMessage({ sent: { n: m.n, ok } })
    },
    async file(m) {
      (files[m.n] ??= []).push(m.data); if (!m.last) return
      const all = files[m.n].map((d) => Uint8Array.from(atob(d), (c) => c.charCodeAt(0))); delete files[m.n]
      const bytes = new Uint8Array(all.reduce((n, a) => n + a.length, 0)); let at = 0; for (const a of all) { bytes.set(a, at); at += a.length }
      let ok = false
      if (await open(m.id)) {
        const b = await until(box, 4000), had = $$("[data-e2e-attachment-item]").length
        if (b) {
          // Handed over as if it had been dropped on the page, made from the page's own parts so it's allowed to read it.
          const t = new W.DataTransfer(); t.items.add(new W.File(into([bytes.buffer]), m.name, into({ type: m.type })))
          for (const k of ["dragenter", "dragover", "drop"]) b.dispatchEvent(new W.DragEvent(k, into({ bubbles: true, cancelable: true, dataTransfer: t })))
          ok = !!await until(() => $$("[data-e2e-attachment-item]").length > had, 8000)
        }
      }
      port?.postMessage({ attached: { n: m.n, ok } })
    },
    async unfile() { for (let b; (b = $("[data-e2e-attachment-remove-button]")); await wait(80)) b.click() },
    async older() { const s = $("[data-e2e-messages-list-scroller]"); press("mws-messages-list .load-more"); if (s) { s.scrollTop = s.scrollTop > 1 ? 0 : 2; s.dispatchEvent(new Event("scroll")); await wait(900); s.scrollTop = s.scrollHeight } },
    async more() { press("mws-conversations-list .load-more"); const s = $("nav.conversation-list"); if (s) { s.scrollTop = s.scrollHeight; s.dispatchEvent(new Event("scroll")) } },
    async list() { if (screen() !== "list") { if (!press("[data-e2e-header-back-button]")) history.back(); if (!await until(() => screen() === "list", 2500)) location.assign(location.pathname.split("/conversations")[0] + "/conversations") } },
    async new() {
      const link = () => $('a[href*="conversations/new"]') ?? $("mw-fab-link a, mw-fab-link button")
      // Inside a chat, the way to a new one is back through the list.
      if (screen() !== "new") { if (!link()) { press("[data-e2e-header-back-button]"); await until(link, 2500) } link()?.click() }
      if (!await until(() => screen() === "new", 4000)) location.assign(location.pathname.split("/conversations")[0] + "/conversations/new")
    },
    async find(m) { const i = await until(() => $("[data-e2e-contact-input]"), 5000); if (i) fill(i, m.text) },
    async pick(m) { if (m.row < 0) press("[data-e2e-send-to-button]"); else $$("[data-e2e-contact-row]")[m.row]?.click() },
    async group() { press("[data-e2e-start-group-chat-button]") },
    async next(m) { const g = $("[data-e2e-group-name-input]"); if (g && m.name) { fill(g, m.name); await wait(150) } press("[data-e2e-next-button]") },
    async answer(m) { press(m.yes ? "mws-dialog [data-e2e-action-button-confirm]" : "mws-dialog [data-e2e-action-button-cancel]") },
    async resend(m) { const e = $$("mws-message-wrapper").find((w) => w.getAttribute("msg-id") === m.id); if (e) $(".resend", e)?.click() },
    async signin() { press("[data-e2e-welcome-page-sign-in-button]") || press("mw-welcome-page-container .profile, mw-main-landing [data-e2e-sign-in-button]") },
    async menu() { press("[data-e2e-conversation-menu-button]") },
    // A picture, small for the screen or whole for keeping.
    async picture(m) {
      const e = shots.get(m.pic)?.deref(); if (!e) { port?.postMessage({ picture: { pic: m.pic, data: "", last: true } }); return }
      if (!m.whole) { port?.postMessage({ picture: { pic: m.pic, data: small(e, m.side || SMALL), last: true } }); return }
      let b = null; try { b = await (await fetch(e.src)).blob() } catch (x) {}
      const all = b ? new Uint8Array(await b.arrayBuffer()) : Uint8Array.from(atob(small(e, 4096)), (c) => c.charCodeAt(0)), step = 393216
      for (let i = 0; i < Math.max(1, all.length); i += step) {
        let s = ""; for (let j = i; j < Math.min(all.length, i + step); j += 8192) s += String.fromCharCode(...all.subarray(j, Math.min(j + 8192, i + step, all.length)))
        port?.postMessage({ picture: { pic: m.pic, whole: true, type: b?.type || "image/jpeg", data: btoa(s), last: i + step >= all.length } })
      }
    }
  }
  // One thing at a time, so that opening one chat can't get in the way of sending to another. Pictures don't move the page.
  let line1 = Promise.resolve()
  const job = (m) => { const f = jobs[m.do]; if (!f) return; const run = () => f(m).catch(() => {}).then(soon); if (m.do === "picture" || m.do === "answer") run(); else line1 = line1.then(run) }

  const listen = () => {
    try { port = browser.runtime.connectNative("messenger") } catch (e) { return }
    sent = {}
    port.onDisconnect.addListener(() => { port = null; setTimeout(listen, 2000) })
    port.onMessage.addListener((m) => { if (m.do) job(m) })
    look()
  }
  new MutationObserver(soon).observe(document, { childList: true, subtree: true, characterData: true, attributes: true, attributeFilter: ["disabled", "aria-checked", "src", "data-e2e-is-unread", "data-e2e-is-muted", "class"] })
  addEventListener("popstate", soon)
  listen()
})()
