// Copies the code next to a pressed button, and says so on the button for a moment.
document.addEventListener('click', async (event) => {
  const button = event.target.closest('button[data-copy]');
  if (!button) return;
  const lines = button.parentElement.querySelectorAll('.code-line');
  const code = [...lines].map((line) => line.textContent.trimEnd()).join('\n');
  try {
    await navigator.clipboard.writeText(code);
    button.textContent = 'Copied';
    button.dataset.copied = '';
  } catch {
    button.textContent = 'Copy failed';
  }
  setTimeout(() => {
    button.textContent = 'Copy';
    delete button.dataset.copied;
  }, 1600);
});
