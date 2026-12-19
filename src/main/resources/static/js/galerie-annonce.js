const grandFormat = document.getElementById("grand-format");
const miniatures = document.querySelectorAll(".galerie-annonce a");
for (const lien of miniatures) {
  lien.addEventListener("click", evenement => {
    if (evenement.ctrlKey || evenement.metaKey || evenement.shiftKey) return;
    evenement.preventDefault();
    grandFormat.src = lien.href;
    grandFormat.alt = lien.querySelector("img").alt;
    for (const autre of miniatures) autre.setAttribute("aria-current", String(autre === lien));
  });
}
