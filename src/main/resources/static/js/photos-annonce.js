"use strict";

const selection = document.querySelector("#selection-photos");
const fichiers = selection.querySelector("#fichiers-photos");
const zone = selection.querySelector(".depot-photo");
const planche = selection.querySelector(".planche-photos");
const erreurPhotos = selection.querySelector("#erreur-photos");
const etatPhotos = selection.querySelector("#etat-photos");
const photos = Array.from(selection.querySelectorAll("[data-photo-id]"), (element, index) => ({
  id: element.dataset.photoId, url: element.dataset.url, nom: "Photo " + (index + 1)
}));
const retraits = new Set();
let principale = photos[0];
let lecture = false;

function afficherPhotos() {
  planche.replaceChildren();
  etatPhotos.textContent = photos.length ? photos.length + " / 10 photos" : "";
  for (const photo of photos) {
    const carte = selection.querySelector("template").content.firstElementChild.cloneNode(true);
    const miniature = carte.querySelector("img");
    miniature.src = photo.url;
    miniature.alt = photo.nom;
    carte.querySelector("span").textContent = photo.nom;
    const choix = carte.querySelector(".choix-photo");
    choix.setAttribute("aria-pressed", String(principale === photo));
    if (principale === photo) choix.textContent = "✓ Photo principale";
    choix.addEventListener("click", () => {
      principale = photo;
      afficherPhotos();
      planche.querySelector('[aria-pressed="true"]').focus();
    });
    carte.querySelector(".retirer-photo").addEventListener("click", () => {
      if (photo.id) retraits.add(photo.id);
      else URL.revokeObjectURL(photo.url);
      photos.splice(photos.indexOf(photo), 1);
      if (principale === photo) principale = photos[0];
      afficherPhotos();
      fichiers.focus();
    });
    planche.append(carte);
  }
}

async function ajouterPhotos(lot) {
  if (lecture) return;
  lecture = true;
  fichiers.disabled = true;
  const erreurs = [];
  try {
    for (const fichier of lot) {
      if (photos.length >= 10) {
        erreurs.push("La sélection est limitée à 10 photos.");
        break;
      }
      let motif;
      if (fichier.size > 5 * 1024 * 1024) motif = "la photo dépasse 5 Mo.";
      else if (!fichier.size) motif = "image illisible, fichier vide.";
      else if (!/\.(jpe?g|png|webp)$/i.test(fichier.name) ||
          !["image/jpeg", "image/png", "image/webp"].includes(fichier.type))
        motif = "format non accepté. Choisissez une image JPG, PNG ou WebP.";
      if (motif) {
        erreurs.push(fichier.name + " — " + motif);
        continue;
      }
      const url = URL.createObjectURL(fichier);
      const image = new Image();
      image.src = url;
      try {
        await image.decode();
        const photo = {nom: fichier.name, url, fichier};
        photos.push(photo);
        principale ??= photo;
      } catch {
        URL.revokeObjectURL(url);
        erreurs.push(fichier.name + " — image illisible.");
      }
    }
    erreurPhotos.hidden = erreurs.length === 0;
    erreurPhotos.textContent = erreurs.join(" ");
    afficherPhotos();
  } finally {
    fichiers.disabled = false;
    lecture = false;
  }
}

selection.hidden = false;
afficherPhotos();
const brouillon = selection.closest("form");
brouillon.addEventListener("submit", evenement => {
  if (lecture) {
    evenement.preventDefault();
    etatPhotos.textContent = "Lecture en cours. Réessayez après le chargement.";
  }
});

// Le navigateur construit le POST multipart habituel, y compris le jeton CSRF.
brouillon.addEventListener("formdata", evenement => {
  const donnees = evenement.formData;
  for (const id of retraits) donnees.append("retraits", id);
  let index = 0;
  for (const photo of photos) {
    const cle = photo.id ? "id-" + photo.id : "new-" + index++;
    if (photo.fichier) donnees.append("fichiers", photo.fichier);
    if (photo === principale) donnees.append("principale", cle);
  }
});
fichiers.addEventListener("change", () => {
  const lot = Array.from(fichiers.files);
  fichiers.value = "";
  ajouterPhotos(lot);
});
zone.addEventListener("dragover", evenement => {
  evenement.preventDefault();
  zone.classList.add("survol");
});
zone.addEventListener("dragleave", () => zone.classList.remove("survol"));
zone.addEventListener("drop", evenement => {
  evenement.preventDefault();
  zone.classList.remove("survol");
  ajouterPhotos(Array.from(evenement.dataTransfer.files));
});
