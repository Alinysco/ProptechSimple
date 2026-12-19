"use strict";

// Démonstration locale : aucune requête réseau ni écriture dans le stockage du navigateur.
const form = document.querySelector("#draft");
const detail = document.querySelector("#detail");
const title = document.querySelector("#page-title");
const checklist = document.querySelectorAll("#checklist li");
const property = form.elements.bienId;
const currency = new Intl.NumberFormat("fr-FR", { minimumFractionDigits: 2, maximumFractionDigits: 2 });
const missing = "À renseigner";

function updateProgress() {
  const titleInput = form.elements.titre;
  const blankTitle = titleInput.value.length > 0 && !titleInput.value.trim();
  titleInput.setCustomValidity(blankTitle ? "Saisissez un titre contenant du texte." : "");
  document.querySelector("#property-info").textContent = property.selectedOptions[0]?.dataset.description || "";

  let completed = 0;
  for (const item of checklist) {
    const field = form.elements.namedItem(item.dataset.field);
    const valid = field.value.trim() !== "" && field.validity.valid;
    item.classList.toggle("complete", valid);
    item.setAttribute("aria-label", item.textContent + (valid ? " — renseigné" : " — à compléter"));
    if (valid) completed++;
  }
  document.querySelector("#progress").value = completed;
  const message = completed === checklist.length ? " · Informations complètes" : "";
  document.querySelector("#summary").textContent = completed + " sur " + checklist.length + " renseignés" + message;
}

function formatAmount(input) {
  return input.value === "" ? missing : currency.format(input.valueAsNumber) + " DH";
}

function showDetail(visible) {
  form.hidden = visible;
  detail.hidden = !visible;
  title.textContent = visible ? "Fiche du brouillon" : "Nouvelle annonce";
  document.title = title.textContent + " · PropTech";
  title.focus();
}

form.addEventListener("input", updateProgress);
form.addEventListener("change", updateProgress);
form.addEventListener("submit", (event) => {
  event.preventDefault();
  updateProgress();
  if (!form.reportValidity()) return;

  const fields = form.elements;
  const date = fields.dateDisponibilite.valueAsDate;
  document.querySelector("#listing-title").textContent = fields.titre.value.trim();
  document.querySelector("#detail-bien").textContent = property.selectedOptions[0].textContent;
  document.querySelector("#detail-conditions").textContent = fields.conditions.value.trim() || missing;
  document.querySelector("#detail-loyer").textContent = formatAmount(fields.loyer);
  document.querySelector("#detail-charges").textContent = formatAmount(fields.charges);
  document.querySelector("#detail-date").textContent = date
    ? date.toLocaleDateString("fr-FR", { dateStyle: "long", timeZone: "UTC" }) : missing;
  showDetail(true);
});

document.querySelector("#back").addEventListener("click", () => showDetail(false));
updateProgress();
document.querySelector("#save").disabled = false;
