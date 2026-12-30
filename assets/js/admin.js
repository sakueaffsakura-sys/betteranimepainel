/* Painel: pequenos ajudantes (o resto está em site.js). */
(() => {
  'use strict';
  // Fecha o menu lateral ao tocar fora (celular).
  document.addEventListener('click', (e) => {
    const side = document.getElementById('adm-side');
    if (side && side.classList.contains('open') && !side.contains(e.target) && !e.target.closest('[data-toggle="#adm-side"]')) side.classList.remove('open');
  });
})();
