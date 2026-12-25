// Shows the drawing around a pressed button over the whole screen, or puts it back.
document.addEventListener('click', (event) => {
  const button = event.target.closest('button[data-expand]');
  if (!button) return;
  if (document.fullscreenElement) document.exitFullscreen();
  else button.closest('figure').requestFullscreen();
});
