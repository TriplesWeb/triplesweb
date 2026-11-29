document.addEventListener('click', (event) => {
    const button = event.target.closest('[data-search-clear]');
    if (!button) return;

    const input = button.previousElementSibling;
    input.value = '';
    input.focus();
    input.dispatchEvent(new Event('input', { bubbles: true }));
});
