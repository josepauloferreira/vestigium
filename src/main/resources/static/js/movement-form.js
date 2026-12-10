// Shows only the fields that apply to the chosen movement type and adds item rows on demand.
(function () {
  const form = document.getElementById("movement-form");
  if (!form) return;

  function applyType() {
    const checked = form.querySelector('input[name="type"]:checked');
    const type = checked ? checked.value : "";
    form.dataset.type = type;
    form.querySelectorAll("[data-show]").forEach(function (el) {
      el.hidden = !el.dataset.show.split(" ").includes(type);
    });
  }

  form.querySelectorAll('input[name="type"]').forEach(function (radio) {
    radio.addEventListener("change", applyType);
  });
  applyType();

  document.getElementById("add-line").addEventListener("click", function () {
    const body = document.getElementById("lines");
    const rows = body.querySelectorAll("tr.line");
    const copy = rows[rows.length - 1].cloneNode(true);
    const index = rows.length;
    copy.querySelectorAll("input, select").forEach(function (field) {
      field.name = field.name.replace(/lines\[\d+]/, "lines[" + index + "]");
      if (field.id) field.id = field.id.replace(/\d+/, String(index));
      if (field.tagName === "INPUT") field.value = "";
    });
    body.appendChild(copy);
    copy.querySelector("input").focus();
  });
})();
