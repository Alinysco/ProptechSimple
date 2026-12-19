'use strict';
// Progressive enhancement only. POST, authorisation and validation remain server-side.
document.querySelectorAll('form[data-confirm]').forEach(form => {
  form.addEventListener('submit', event => {
    if (!window.confirm(form.dataset.confirm)) event.preventDefault();
  });
});
const navigation = document.querySelector('.navigation');
if (navigation && window.matchMedia('(max-width: 760px)').matches) navigation.open = false;
document.querySelectorAll('.navigation a').forEach(link => {
  const path = new URL(link.href).pathname;
  if (window.location.pathname === path || (path.includes('/patrimoine/') && window.location.pathname.startsWith(path + '/'))) {
    link.setAttribute('aria-current', 'page');
  }
});
