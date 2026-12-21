'use strict';
const updateButton = document.getElementById('updates');
if (updateButton) updateButton.addEventListener('click', () => {
  if (location.hostname === 'appassets.androidplatform.net') window.prompt('SWITZ_UPDATES', '');
  else location.href = 'https://github.com/Junedkhjh/swz-auto-drawing/releases/latest';
});
