const tableau = document.querySelector('.kanban[data-agent="true"]');
if (tableau) {
  let carte;
  tableau.addEventListener('dragstart', e => {
    carte = e.target.closest('article[draggable="true"]');
    if (carte) e.dataTransfer.setData('text/plain', 'dossier');
  });
  tableau.addEventListener('dragend', () => { carte = null; });
  function destination(e) {
    const colonne = e.target.closest('[data-colonne]');
    const select = carte?.querySelector('select[name="statut"]');
    if (colonne && select && Array.from(select.options).some(o => o.value === colonne.dataset.colonne))
      return { colonne, select };
  }
  tableau.addEventListener('dragover', e => { if (destination(e)) e.preventDefault(); });
  tableau.addEventListener('drop', e => {
    const dest = destination(e);
    if (!dest) return;
    e.preventDefault();
    if (window.confirm('Enregistrer cette décision pour ce dossier ?')) {
      dest.select.value = dest.colonne.dataset.colonne;
      dest.select.form.requestSubmit();
    }
  });
}
