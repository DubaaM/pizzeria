'use strict';

const homeHeader = document.getElementById('home-header');
if (homeHeader) {
    const updateHomeHeader = () => {
        homeHeader.classList.toggle('is-scrolled', window.scrollY > 20);
    };
    window.addEventListener('scroll', updateHomeHeader, { passive: true });
    updateHomeHeader();
}

document.querySelectorAll('[data-pizza-image]').forEach((image) => {
    const show = () => {
        if (image.naturalWidth > 0) image.classList.add('loaded');
    };
    image.addEventListener('load', show);
    image.addEventListener('error', () => image.remove());
    if (image.complete) {
        if (image.naturalWidth > 0) show();
        else image.remove();
    }
});

document.querySelectorAll('[data-toggle-password]').forEach((button) => {
    const input = document.getElementById(button.dataset.togglePassword);
    if (!input) return;
    button.addEventListener('click', () => {
        const show = input.type === 'password';
        input.type = show ? 'text' : 'password';
        button.textContent = show ? 'Skryť' : 'Zobraziť';
        button.setAttribute('aria-pressed', String(show));
    });
});

document.querySelectorAll('[data-password-rules]').forEach((input) => {
    const rules = input.closest('.field').querySelector('.password-rules');
    const update = () => {
        const value = input.value;
        const checks = {
            length: [...value].length >= 8,
            bytes: new TextEncoder().encode(value).length <= 72,
            upper: /\p{Uppercase}/u.test(value),
            lower: /\p{Lowercase}/u.test(value),
            digit: /\p{Decimal_Number}/u.test(value),
            symbol: /[\p{P}\p{S}]/u.test(value)
        };
        Object.entries(checks).forEach(([name, passed]) => {
            rules.querySelector(`[data-rule="${name}"]`).classList.toggle('passed', passed);
        });
    };
    input.addEventListener('input', update);
    update();
});

document.querySelectorAll('.toast-close').forEach((button) => {
    button.addEventListener('click', () => button.closest('.toast').remove());
});

const dialog = document.getElementById('confirm-dialog');
if (dialog && typeof dialog.showModal === 'function') {
    let pendingForm = null;
    let submitter = null;
    document.querySelectorAll('form[data-confirm]').forEach((form) => {
        form.addEventListener('submit', (event) => {
            event.preventDefault();
            pendingForm = form;
            submitter = event.submitter;
            document.getElementById('confirm-message').textContent = form.dataset.confirm;
            dialog.showModal();
        });
    });
    dialog.querySelector('[data-dialog-cancel]').addEventListener('click', () => dialog.close());
    dialog.querySelector('[data-dialog-confirm]').addEventListener('click', () => {
        const form = pendingForm;
        const button = submitter;
        dialog.close();
        if (form) {
            if (button && button.name) {
                const hidden = document.createElement('input');
                hidden.type = 'hidden';
                hidden.name = button.name;
                hidden.value = button.value;
                form.appendChild(hidden);
            }
            HTMLFormElement.prototype.submit.call(form);
        }
    });
    dialog.addEventListener('close', () => { pendingForm = null; submitter = null; });
}
