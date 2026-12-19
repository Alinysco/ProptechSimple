document.querySelectorAll(".ouvrir-confirmation").forEach(bouton => {
  const fenetre = document.getElementById(bouton.getAttribute("aria-controls"));
  bouton.addEventListener("click", () => fenetre.showModal());
  fenetre.querySelector(".annuler-confirmation").addEventListener("click", () => fenetre.close());
});
