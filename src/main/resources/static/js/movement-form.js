// Entry screen: show only the fields of the chosen type, name the submit button after the
// action, show each item's balance as it is typed, and add item lines on demand.
(function () {
  const form = document.getElementById("movement-form");
  if (!form) return;
  const submit = document.getElementById("submit");
  const labels = {
    EXIT: "Registrar saída", ENTRY: "Registrar entrada", RETURN: "Registrar devolução",
    ADJUSTMENT: "Registrar ajuste", INITIAL_STOCK: "Registrar estoque inicial"
  };
  const options = new Map();
  (window.vestigiumItems || []).forEach(function (i) {
    options.set(i.name.toLowerCase(), { balance: parseFloat(i.balance), label: i.label });
  });

  function type() {
    const checked = form.querySelector('input[name="type"]:checked');
    return checked ? checked.value : "";
  }

  function applyType() {
    const current = type();
    form.querySelectorAll("[data-show]").forEach(function (el) {
      const show = el.dataset.show.split(" ").includes(current);
      el.hidden = !show;
      el.querySelectorAll("input, select").forEach(function (f) { f.disabled = !show; });
    });
    if (labels[current]) submit.textContent = labels[current];
    form.querySelectorAll(".line").forEach(showBalance);
  }

  function parse(text) {
    if (!text || text.indexOf(".") >= 0) return NaN;
    return parseFloat(text.replace(",", "."));
  }

  function showBalance(line) {
    const name = line.querySelector('input[name$=".item"]').value.trim().toLowerCase();
    const out = line.querySelector(".item-balance");
    const item = options.get(name);
    out.classList.remove("short");
    if (!name) { out.textContent = ""; return; }
    if (!item) { out.textContent = "Item não encontrado: escolha um da lista"; return; }
    out.textContent = "Saldo: " + item.label;
    const qty = parse(line.querySelector('input[name$=".quantity"]').value);
    const removes = type() === "EXIT" ||
      (type() === "ADJUSTMENT" && line.querySelector('select[name$=".direction"]').value === "-");
    if (removes && qty > item.balance) {
      out.textContent += " — insuficiente";
      out.classList.add("short");
    }
  }

  form.addEventListener("input", function (e) {
    const line = e.target.closest(".line");
    if (line) showBalance(line);
  });
  form.addEventListener("change", function (e) {
    if (e.target.name === "type") applyType();
    const line = e.target.closest(".line");
    if (line) showBalance(line);
  });

  document.getElementById("add-line").addEventListener("click", function () {
    const lines = document.getElementById("lines");
    const all = lines.querySelectorAll(".line");
    const copy = all[all.length - 1].cloneNode(true);
    const index = all.length;
    copy.querySelectorAll("input, select, label").forEach(function (el) {
      if (el.name) el.name = el.name.replace(/lines\[\d+]/, "lines[" + index + "]");
      if (el.id) el.id = el.id.replace(/\d+/, String(index));
      if (el.htmlFor) el.htmlFor = el.htmlFor.replace(/\d+/, String(index));
      if (el.tagName === "INPUT") { el.value = ""; el.removeAttribute("autofocus"); }
    });
    copy.querySelector(".item-balance").textContent = "";
    lines.appendChild(copy);
    copy.querySelector("input").focus();
  });

  applyType();
})();
