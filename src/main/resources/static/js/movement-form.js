// Lançar: show only the fields of the chosen type, preview each line's balance
// ("13 → 11 pares"), add and remove lines, and submit with Ctrl+Enter.
(function () {
  const form = document.getElementById("movement-form");
  if (!form) return;
  const lines = document.getElementById("lines");
  const label = document.getElementById("submit-label");
  const summary = document.getElementById("summary");
  const labels = {
    EXIT: "Registrar saída", ENTRY: "Registrar entrada", RETURN: "Registrar devolução",
    ADJUSTMENT: "Registrar ajuste", INITIAL_STOCK: "Registrar estoque inicial"
  };
  const items = new Map();
  (window.vestigiumItems || []).forEach(function (i) { items.set(i.name.toLowerCase(), i); });
  const intl = new Intl.NumberFormat("pt-BR", { maximumFractionDigits: 3 });
  const nf = { format: function (n) { return intl.format(n).replace("-", "\u2212"); } };

  function type() {
    const checked = form.querySelector('input[name="type"]:checked');
    return checked ? checked.value : "";
  }
  function parse(text) {
    if (!text || /\./.test(text) || !/^[+-]?\d+(,\d+)?$/.test(text.trim())) return NaN;
    return parseFloat(text.trim().replace(",", "."));
  }
  function signFor(line) {
    const t = type();
    if (t === "EXIT") return -1;
    if (t === "ADJUSTMENT") return line.querySelector('select[name$=".direction"]').value === "-" ? -1 : 1;
    return 1;
  }
  function unitName(item, qty) { return Math.abs(qty) === 1 ? item.unit : item.units; }

  function update(line) {
    const name = line.querySelector('input[name$=".item"]').value.trim();
    const qtyText = line.querySelector('input[name$=".quantity"]').value;
    const live = line.querySelector(".live");
    const preview = line.querySelector(".preview");
    const suffix = line.querySelector(".suffix");
    const item = items.get(name.toLowerCase());
    live.classList.toggle("unknown", !!name && !item);
    if (!name) { live.textContent = ""; preview.textContent = ""; suffix.textContent = ""; return; }
    if (!item) { live.textContent = "Item não encontrado: escolha um da lista"; preview.textContent = ""; suffix.textContent = ""; return; }
    const balance = parseFloat(item.balance);
    const qty = parse(qtyText);
    suffix.textContent = unitName(item, isNaN(qty) ? 2 : qty);
    line.querySelector('input[name$=".quantity"]').style.paddingRight = suffix.offsetWidth + 18 + "px";
    live.textContent = "Saldo: " + item.label;
    if (isNaN(qty)) { preview.textContent = nf.format(balance); return; }
    const after = type() === "INITIAL_STOCK" ? balance + qty : balance + signFor(line) * qty;
    preview.innerHTML = "";
    const before = document.createElement("span"); before.textContent = nf.format(balance);
    const arrow = document.createElement("span"); arrow.className = "arrow"; arrow.textContent = "→";
    const result = document.createElement("span"); result.className = "after" + (after < 0 ? " short" : "");
    result.textContent = nf.format(after) + " " + unitName(item, after);
    preview.append(before, arrow, result);
  }

  function refresh() {
    const t = type();
    form.querySelectorAll("[data-show]").forEach(function (el) {
      const show = el.dataset.show.split(" ").includes(t);
      el.hidden = !show;
      if (el.matches("input, select")) el.disabled = !show;
      el.querySelectorAll("input, select").forEach(function (f) { f.disabled = !show; });
    });
    if (labels[t]) label.textContent = labels[t];
    const all = lines.querySelectorAll(".line");
    let filled = 0;
    all.forEach(function (line) {
      update(line);
      if (line.querySelector('input[name$=".item"]').value.trim()) filled++;
      line.querySelector(".remove").hidden = all.length === 1;
    });
    summary.textContent = filled === 0 ? "" : filled + (filled === 1 ? " item" : " itens");
  }

  function renumber() {
    lines.querySelectorAll(".line").forEach(function (line, index) {
      line.querySelectorAll("input, select, label").forEach(function (el) {
        if (el.name) el.name = el.name.replace(/lines\[\d+]/, "lines[" + index + "]");
        if (el.id) el.id = el.id.replace(/lines\d+/, "lines" + index);
        if (el.htmlFor) el.htmlFor = el.htmlFor.replace(/lines\d+/, "lines" + index);
      });
    });
  }

  document.getElementById("add-line").addEventListener("click", function () {
    const all = lines.querySelectorAll(".line");
    const copy = all[all.length - 1].cloneNode(true);
    copy.querySelectorAll("input").forEach(function (el) { el.value = ""; el.removeAttribute("autofocus"); });
    copy.querySelectorAll("select").forEach(function (el) { el.selectedIndex = 0; });
    lines.appendChild(copy);
    renumber();
    refresh();
    copy.querySelector('input[name$=".item"]').focus();
  });

  lines.addEventListener("click", function (e) {
    const remove = e.target.closest(".remove");
    if (!remove) return;
    remove.closest(".line").remove();
    renumber();
    refresh();
  });

  form.addEventListener("input", refresh);
  form.addEventListener("change", refresh);
  form.addEventListener("keydown", function (e) {
    if (e.key === "Enter" && (e.ctrlKey || e.metaKey)) { e.preventDefault(); form.requestSubmit(); }
  });
  refresh();
})();
