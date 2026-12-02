// Turns the fragment of an invite link into a link InTouch understands.
// The fragment is never sent to the server; this file makes no network calls.
(function () {
  const source = location.hash.replace(/^#/, "") || location.search.replace(/^\?/, "");
  const params = new URLSearchParams(source);

  const title = document.getElementById("join-title");
  const lead = document.getElementById("join-lead");
  const note = document.getElementById("join-note");
  const open = document.getElementById("join-open");
  const nameEl = document.getElementById("join-name");
  const keyEl = document.getElementById("join-key");
  const copy = document.getElementById("join-copy");
  const fine = document.getElementById("join-fine");
  if (!title || !open || !nameEl || !keyEl) return;

  const version = params.get("v");
  const id = (params.get("id") || "").toLowerCase();
  const publicKey = params.get("pk") || "";
  const name = (params.get("name") || "").trim();
  const route = params.get("t") || (params.get("h") && params.get("p"));
  const valid =
    (version === "1" || version === "2") &&
    /^[0-9a-f]{32}$/.test(id) &&
    publicKey.length > 40 &&
    Boolean(route);

  if (!valid) {
    title.textContent = "This invite is incomplete.";
    lead.textContent =
      "The link is missing a key, a route, or both. Ask the sender to show their code again " +
      "or to send a fresh invite.";
    nameEl.textContent = "No valid key";
    keyEl.textContent = "A complete invite ends with #v=2&id=…&pk=…&t=…";
    note.textContent =
      "Nothing was changed or submitted. This page only reads the part of the link after #.";
    open.textContent = "Get InTouch";
    open.href = "/#download";
    if (copy) copy.hidden = true;
    if (fine) fine.textContent = "There is no account to recover and no invite to guess.";
    return;
  }

  const displayName = name || "a new contact";
  const shortKey = id.slice(0, 8) + "…" + id.slice(-8);
  const appLink = "intouch://pair?" + source;
  const shareLink = "https://intouch.cculture.net/join#" + source;

  document.title = displayName + " invited you — InTouch";
  title.textContent = "A private line, just for two.";
  lead.textContent =
    displayName +
    " wants to talk on InTouch: end-to-end encrypted, no account and no server that can " +
    "read the messages. Open the invite on the Android phone where you want the conversation " +
    "to live.";
  nameEl.textContent = displayName;
  keyEl.textContent = "key " + shortKey;
  open.href = appLink;
  open.innerHTML =
    '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" ' +
    'stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">' +
    '<path d="M5 12h14m-6-6 6 6-6 6"/></svg> Open InTouch';
  fine.textContent =
    "The invite is only a key and a route. It cannot read your messages and it is not an account.";

  if (copy) {
    copy.hidden = false;
    copy.dataset.copy = shareLink;
    copy.textContent = "Copy invite link";
  }

  // If the custom scheme is not handled (InTouch not installed), say so instead
  // of leaving the person staring at a button that did nothing.
  let leftPage = false;
  document.addEventListener("visibilitychange", () => {
    if (document.hidden) leftPage = true;
  });
  open.addEventListener("click", () => {
    setTimeout(() => {
      if (leftPage || document.hidden) return;
      note.innerHTML =
        "If nothing opened, InTouch is probably not installed yet. " +
        '<a href="/#download">Get the signed APK</a>, then tap the invite again.';
    }, 1600);
  });
})();
