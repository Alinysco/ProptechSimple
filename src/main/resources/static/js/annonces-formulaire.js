"use strict";

const form = document.querySelector("#draft");
const checklist = document.querySelectorAll("#checklist li");

function mettreAJourCompletude() {
  const champs = form.elements;
  champs.titre.setCustomValidity(champs.titre.value && !champs.titre.value.trim()
    ? "Saisissez un titre contenant du texte." : "");
  const loyer = champs.loyer.value.replace(",", ".");
  champs.loyer.setCustomValidity(loyer !== "" && Number(loyer) <= 0
    ? "Le loyer doit être strictement positif." : "");

  // Après une erreur de date, le champ texte conserve même une saisie illisible.
  const date = champs.dateDisponibilite;
  if (date.type === "text") {
    const controle = document.createElement("input");
    controle.type = "date";
    controle.value = date.value;
    date.setCustomValidity(date.value && !controle.value ? "Utilisez le format AAAA-MM-JJ." : "");
  }

  let score = 0;
  for (const item of checklist) {
    const champ = champs.namedItem(item.dataset.field);
    const complet = champ.value.trim() !== "" && champ.validity.valid;
    item.classList.toggle("complete", complet);
    item.setAttribute("aria-label", item.textContent + (complet ? " — renseigné" : " — à compléter"));
    if (complet) score++;
  }
  document.querySelector("#progress").value = score;
  document.querySelector("#summary").textContent = score + " sur 6 renseignés";
}

form.addEventListener("input", mettreAJourCompletude);
form.addEventListener("change", mettreAJourCompletude);
mettreAJourCompletude();
document.querySelector("#completude").hidden = false;
