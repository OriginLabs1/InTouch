// InTouch site — the only script on the page. No analytics, no network calls.
document.addEventListener("click", async (event) => {
  const button = event.target.closest(".copy");
  if (!button) return;
  const value = button.getAttribute("data-copy") || "";
  const original = button.textContent;

  const done = () => {
    button.textContent = "Copied";
    setTimeout(() => { button.textContent = original; }, 1400);
  };

  try {
    if (navigator.clipboard && window.isSecureContext) {
      await navigator.clipboard.writeText(value);
      done();
      return;
    }
    throw new Error("clipboard unavailable");
  } catch {
    // Fallback: old-school copy, then leave the text selected for manual copying.
    const field = document.createElement("textarea");
    field.value = value;
    field.setAttribute("readonly", "");
    field.style.position = "fixed";
    field.style.opacity = "0";
    document.body.appendChild(field);
    field.select();
    const copied = document.execCommand && document.execCommand("copy");
    document.body.removeChild(field);
    if (copied) {
      done();
      return;
    }
    const code = button.parentElement.querySelector("code");
    if (code) {
      const range = document.createRange();
      range.selectNodeContents(code);
      const selection = window.getSelection();
      selection.removeAllRanges();
      selection.addRange(range);
    }
    button.textContent = "Press Ctrl+C";
    setTimeout(() => { button.textContent = original; }, 2400);
  }
});

// Highlight the table-of-contents entry for the section in view.
(function () {
  const links = Array.from(document.querySelectorAll(".toc a[href^='#']"));
  if (!links.length) return;
  const entries = links
    .map((link) => ({ link, section: document.querySelector(link.getAttribute("href")) }))
    .filter((entry) => entry.section);

  const update = () => {
    const line = window.innerHeight * 0.25;
    let current = entries[0];
    for (const entry of entries) {
      if (entry.section.getBoundingClientRect().top <= line) current = entry;
    }
    for (const entry of entries) {
      entry.link.classList.toggle("is-active", entry === current);
    }
  };

  document.addEventListener("scroll", update, { passive: true });
  window.addEventListener("resize", update);
  update();
})();
