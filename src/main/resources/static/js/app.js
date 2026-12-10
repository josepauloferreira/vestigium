// Small behaviours shared by every page. The pages work without this script.
(function () {
  // "/" focuses the page search, as in many desktop apps.
  document.addEventListener("keydown", function (e) {
    if (e.key !== "/" || e.ctrlKey || e.metaKey || e.altKey) return;
    const tag = (document.activeElement && document.activeElement.tagName) || "";
    if (tag === "INPUT" || tag === "TEXTAREA" || tag === "SELECT") return;
    const search = document.querySelector("[data-search]");
    if (search) { e.preventDefault(); search.focus(); search.select(); }
  });

  // Confirmation dialogs: <button data-dialog="id"> opens <dialog id="id">.
  document.addEventListener("click", function (e) {
    const opener = e.target.closest("[data-dialog]");
    if (opener) {
      const dialog = document.getElementById(opener.dataset.dialog);
      if (dialog && dialog.showModal) {
        e.preventDefault();
        dialog.showModal();
        const first = dialog.querySelector("[autofocus], [data-initial-focus]");
        if (first) first.focus();
      }
    }
    const closer = e.target.closest("[data-close]");
    if (closer) { e.preventDefault(); closer.closest("dialog").close(); }
  });

  // Guard against double submission and show progress on the button that was used.
  document.addEventListener("submit", function (e) {
    const form = e.target;
    if (form.dataset.submitting) { e.preventDefault(); return; }
    form.dataset.submitting = "1";
    const button = e.submitter || form.querySelector("[type=submit]");
    if (button && button.dataset.busy) {
      button.style.minWidth = button.offsetWidth + "px";
      button.setAttribute("aria-busy", "true");
      button.textContent = button.dataset.busy;
    }
    setTimeout(function () { if (button) button.disabled = true; }, 0);
  });
})();

// Filters that apply as soon as they change.
document.addEventListener("change", function (e) {
  if (e.target.matches("[data-autosubmit]")) e.target.form.requestSubmit();
});

document.addEventListener("click", function (e) {
  if (e.target.closest("[data-print]")) window.print();
});

// Estoque mínimo: copy each suggestion into its field when the field is still empty.
document.addEventListener("click", function (e) {
  if (!e.target.closest("[data-fill-suggestions]")) return;
  let filled = 0;
  document.querySelectorAll("input[data-suggested]").forEach(function (input) {
    if (input.value.trim() === "") {
      input.value = input.dataset.suggested;
      filled++;
    }
  });
  const first = document.querySelector("input[data-suggested]");
  if (filled > 0 && first) first.focus();
});
