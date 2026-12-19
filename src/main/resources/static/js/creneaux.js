// Les dates du calendrier sont locales, comme les champs datetime-local.
document.querySelectorAll("[data-jour]").forEach(lien => {
  lien.addEventListener("click", () => {
    const jour = lien.dataset.jour;
    const debut = document.getElementById("debut");
    debut.value = jour + "T09:00";
    document.getElementById("fin").value = jour + "T10:00";
    debut.focus();
  });
});

// Une heure de l’agence occupe une ligne, sans conversion de fuseau.
const agenda = document.querySelector(".cadre-agenda");
if (agenda) {
  const minutes = heure => Number(heure.slice(0, 2)) * 60 + Number(heure.slice(3, 5));
  let premiereMinute = 8 * 60;

  function positionner(bloc, debut, fin) {
    bloc.style.top = (debut / 1440 * 100) + "%";
    bloc.style.height = ((fin - debut) / 1440 * 100) + "%";
    bloc.title = bloc.textContent;
    premiereMinute = Math.min(premiereMinute, debut);
  }

  for (const colonne of agenda.querySelectorAll(".col-jour")) {
    const date = colonne.dataset.date;
    for (const bloc of colonne.querySelectorAll(".bloc-libre")) {
      const [debut, fin] = bloc.textContent.split(" – ");
      positionner(bloc, minutes(debut), minutes(fin));
    }
    for (const visite of document.querySelectorAll("[data-visite]")) {
      const { debut, fin } = visite.dataset;
      if (date < debut.slice(0, 10) || date > fin.slice(0, 10)) continue;
      const min = debut.startsWith(date) ? minutes(debut.slice(11)) : 0;
      const max = fin.startsWith(date) ? minutes(fin.slice(11)) : 1440;
      if (max <= min) continue;
      const lien = document.createElement("a");
      lien.href = visite.parentElement.querySelector("a").href + "/" + visite.dataset.visite;
      lien.textContent = visite.textContent;
      lien.className = "bloc-visite";
      colonne.append(lien);
      positionner(lien, min, max);
    }
    colonne.addEventListener("click", evenement => {
      if (evenement.target !== colonne) return;
      const heure = Math.min(23, Math.floor(evenement.offsetY / colonne.clientHeight * 24));
      const debut = document.getElementById("debut");
      debut.value = date + "T" + String(heure).padStart(2, "0") + ":00";
      const fin = document.getElementById("fin");
      fin.value = debut.value;
      fin.valueAsNumber += 3600000;
      debut.focus();
      debut.scrollIntoView({block:"center"});
    });
  }
  agenda.classList.add("actif");
  agenda.scrollTop = Math.max(0, premiereMinute / 60 - 0.5) * agenda.querySelector(".heures > div:last-child").offsetHeight;
}
