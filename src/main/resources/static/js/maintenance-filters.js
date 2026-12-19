'use strict';

document.addEventListener('DOMContentLoaded', () => {
  initTableFilter('incidents-table-root');
  initTableFilter('interventions-table-root');
  initIncidentPreview();
  initCorrectionHistory();
  translateMaintenanceMessages();
});

function initTableFilter(rootId) {
  const root = document.getElementById(rootId);
  if (!root) {
    return;
  }

  const searchInput = root.querySelector('[data-filter-search]');
  const selects = Array.from(root.querySelectorAll('[data-filter-select]'));
  const rows = Array.from(root.querySelectorAll('tbody tr[data-row]'));
  const countEl = root.querySelector('[data-filter-count]');
  const emptyFiltered = root.querySelector('[data-filter-empty]');

  if (!rows.length) {
    return;
  }

  const applyFilter = () => {
    const query = (searchInput ? searchInput.value : '').trim().toLowerCase();
    const activeSelects = selects
      .map(select => ({
        attr: select.getAttribute('data-filter-select'),
        value: select.value.trim().toUpperCase()
      }))
      .filter(f => f.value !== '');

    let visible = 0;
    for (const row of rows) {
      const haystack = (row.getAttribute('data-search') || row.textContent || '').toLowerCase();
      const matchesText = !query || haystack.includes(query);
      const matchesSelects = activeSelects.every(f => {
        const rowVal = (row.getAttribute(`data-${f.attr}`) || '').toUpperCase();
        return rowVal === f.value;
      });

      const show = matchesText && matchesSelects;
      row.hidden = !show;
      if (show) {
        visible += 1;
      }
    }

    if (countEl) {
      const noun = countEl.getAttribute('data-noun') || 'element(s)';
      countEl.textContent = `${visible} ${noun}`;
    }
    if (emptyFiltered) {
      emptyFiltered.hidden = visible > 0;
    }
  };

  if (searchInput) {
    searchInput.addEventListener('input', applyFilter);
  }
  for (const select of selects) {
    select.addEventListener('change', applyFilter);
  }
}

function initIncidentPreview() {
  const form = document.getElementById('form-nouvel-incident');
  if (!form) {
    return;
  }

  const bienSelect = form.querySelector('#bienId');
  const catSelect = form.querySelector('#categorie');
  const prioSelect = form.querySelector('#priorite');

  const outBien = document.getElementById('recap-bien');
  const outCat = document.getElementById('recap-categorie');
  const outPrio = document.getElementById('recap-priorite');

  const update = () => {
    if (bienSelect && outBien) {
      const opt = bienSelect.options[bienSelect.selectedIndex];
      outBien.textContent = opt ? opt.textContent : '-';
    }
    if (catSelect && outCat) {
      outCat.textContent = catSelect.options[catSelect.selectedIndex]?.textContent || '-';
    }
    if (prioSelect && outPrio) {
      outPrio.textContent = prioSelect.options[prioSelect.selectedIndex]?.textContent || '-';
    }
  };

  [bienSelect, catSelect, prioSelect].forEach(el => {
    if (el) {
      el.addEventListener('change', update);
    }
  });
  update();
}

function initCorrectionHistory() {
  const labels = { dateDebut: 'Date de début', dateFin: 'Date de fin', cout: 'Coût', rapport: 'Rapport' };
  const pattern = /(?:^|;\s*)(dateDebut|dateFin|cout|rapport)=([\s\S]*?)(?=;\s*(?:dateDebut|dateFin|cout|rapport)=|$)/g;
  document.querySelectorAll('[data-correction-row]').forEach(row => {
    const cells = Array.from(row.querySelectorAll('[data-correction-values]'));
    if (cells.length !== 2) return;
    const parsed = cells.map(cell => {
      const values = new Map();
      let match;
      while ((match = pattern.exec(cell.textContent || '')) !== null) values.set(match[1], match[2].trim());
      pattern.lastIndex = 0;
      return values;
    });
    if (parsed.some(values => values.size === 0)) return;
    const keys = Array.from(new Set([...parsed[0].keys(), ...parsed[1].keys()]));
    cells.forEach((cell, index) => {
      cell.textContent = '';
      keys.forEach((key, position) => {
        if (position) cell.append(document.createElement('br'));
        const line = document.createElement('span');
        line.append(document.createTextNode(`${labels[key] || key} : `));
        const value = document.createElement('span');
        value.textContent = parsed[index].get(key) || '—';
        if (parsed[0].get(key) !== parsed[1].get(key)) {
          const strong = document.createElement('strong');
          strong.append(value);
          line.append(strong);
        } else {
          line.append(value);
        }
        cell.append(line);
      });
    });
  });
}

function translateMaintenanceMessages() {
  const translations = new Map([
    ['Incident signale', 'Incident signalé'],
    ['Incident classe', 'Incident classé'],
    ['Prestataire affecte', 'Prestataire affecté'],
    ['Incident cloture', 'Incident clôturé'],
    ['Intervention mise a jour', 'Intervention mise à jour'],
    ['Intervention cloturee', 'Intervention clôturée'],
    ['Correction enregistree', 'Correction enregistrée'],
    ['Synchronisation du rapport relancee', 'Synchronisation du rapport relancée'],
    ['Description obligatoire (2000 caracteres maximum)', 'Description obligatoire (2 000 caractères maximum).'],
    ['Bien introuvable ou archive', 'Bien introuvable ou archivé.'],
    ['Categorie invalide', 'Catégorie invalide.'],
    ['Priorite invalide', 'Priorité invalide.'],
    ['Acces refuse', 'Accès refusé.'],
    ['Seul un incident resolu peut etre cloture', 'Seul un incident résolu peut être clôturé.'],
    ['Incident deja cloture', 'Incident déjà clôturé.'],
    ['Aucun contrat actif pour ce bien', 'Aucun contrat actif pour ce bien.'],
    ['Intervention cloturee : modification directe interdite', 'Intervention clôturée : la modification directe est interdite.'],
    ['Rapport obligatoire', 'Le rapport est obligatoire.'],
    ['Date de fin obligatoire', 'La date de fin est obligatoire.'],
    ['La date de fin precede la date de debut', 'La date de fin précède la date de début.'],
    ['Intervention deja terminee, en attente de cloture', 'Intervention déjà terminée, en attente de clôture.'],
    ['Seule une intervention terminee peut etre cloturee', 'Seule une intervention terminée peut être clôturée.'],
    ['Motif obligatoire (500 caracteres maximum)', 'Motif obligatoire (500 caractères maximum).'],
    ['Aucune valeur a corriger', 'Aucune valeur à corriger.'],
    ['Seule une intervention cloturee se corrige par ce biais', 'Seule une intervention clôturée peut être corrigée de cette façon.'],
    ['Observations du rapport obligatoires', 'Les observations du rapport sont obligatoires.'],
    ['Cout obligatoire et positif ou nul', 'Le coût est obligatoire et doit être positif ou nul.'],
    ['La date de debut doit preceder la date de fin', 'La date de début doit précéder la date de fin.'],
    ['Aucun evenement de rapport a relancer', 'Aucun événement de rapport à relancer.'],
    ['Le rapport est deja synchronise', 'Le rapport est déjà synchronisé.'],
    ['Synchronisation deja en cours', 'La synchronisation est déjà en cours.'],
    ['La date de debut doit preceder la date de fin', 'La date de début doit précéder la date de fin.'],
    ['Impossible de serialiser le rapport technique', 'Impossible de sérialiser le rapport technique.']
  ]);
  document.querySelectorAll('p.avis.succes, p.avis.refus').forEach(message => {
    const original = (message.textContent || '').trim();
    if (translations.has(original)) message.textContent = translations.get(original);
  });
}
