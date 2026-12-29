'use strict';

const cartSection = document.getElementById('cart');
if (cartSection) {
    const MIN = 1;
    const MAX = 20;
    const RETRY = 'Počet kusov sa nepodarilo uložiť. Obnovte stránku a skúste to znova.';
    const totalText = document.getElementById('cart-total');
    let saving = false;
    let afterSaving = null;
    let toast = null;

    // Restarting the class plays the short CSS animation again.
    const show = (element, text) => {
        if (element.textContent === text) return;
        element.textContent = text;
        element.classList.remove('is-changed');
        void element.offsetWidth;
        element.classList.add('is-changed');
    };

    const showError = (message) => {
        if (toast) toast.remove();
        toast = document.createElement('div');
        toast.className = 'toast toast-error';
        toast.setAttribute('role', 'alert');
        const text = document.createElement('span');
        text.textContent = message;
        const close = document.createElement('button');
        close.type = 'button';
        close.className = 'toast-close';
        close.setAttribute('aria-label', 'Zavrieť');
        close.textContent = '×';
        const current = toast;
        close.addEventListener('click', () => current.remove());
        toast.append(text, close);
        document.querySelector('.toast-stack').append(toast);
    };

    const items = [...cartSection.querySelectorAll('[data-cart-quantity]')].map((form) => {
        const quantityText = form.querySelector('[data-quantity]');
        const quantity = Number(quantityText.textContent);
        return {
            form, quantityText, saved: quantity, wanted: quantity,
            minus: form.querySelector('[data-step="-1"]'),
            plus: form.querySelector('[data-step="1"]'),
            lineTotal: form.closest('.cart-row').querySelector('[data-line-total]')
        };
    });

    const showQuantity = (item) => {
        show(item.quantityText, String(item.wanted));
        const focused = document.activeElement;
        item.minus.disabled = item.wanted <= MIN;
        item.plus.disabled = item.wanted >= MAX;
        // A disabled button loses the keyboard focus, so it moves to the other one.
        if (focused === item.minus && item.minus.disabled) item.plus.focus();
        if (focused === item.plus && item.plus.disabled) item.minus.focus();
    };

    const showCount = (count) => {
        const badge = document.querySelector('.cart-count');
        if (!badge) return;
        show(badge, String(count));
        badge.closest('a').setAttribute('aria-label', `Košík, počet kusov: ${count}`);
    };

    /** Returns false when the page is being left for the login. */
    const send = async (item) => {
        const quantity = item.wanted;
        let message = RETRY;
        try {
            const body = new URLSearchParams(new FormData(item.form));
            body.set('quantity', String(quantity));
            const response = await fetch(item.form.getAttribute('action'), {
                method: 'POST',
                headers: { Accept: 'application/json', 'X-Requested-With': 'XMLHttpRequest' },
                body,
                redirect: 'manual',
                signal: AbortSignal.timeout(10000)
            });
            // An expired session has no CSRF token and gives 403. The cart page leads to the login and back.
            if (response.type === 'opaqueredirect' || response.status === 401 || response.status === 403) {
                window.location.assign(cartSection.dataset.cartUrl);
                return false;
            }
            if (response.status === 404) message = 'Položka už nie je v košíku. Obnovte stránku.';
            if (response.status === 400) message = (await response.json()).message || RETRY;
            if (!response.ok) throw new Error(`HTTP ${response.status}`);
            const result = await response.json();
            item.saved = result.quantity;
            // The user may have clicked again meanwhile; then the newer quantity stays and is sent next.
            if (item.wanted === quantity) item.wanted = result.quantity;
            showQuantity(item);
            show(item.lineTotal, result.lineTotal);
            show(totalText, result.total);
            showCount(result.count);
        } catch {
            item.wanted = item.saved;
            afterSaving = null;
            showQuantity(item);
            showError(message);
        }
        return true;
    };

    // One request at a time for the whole cart: an older answer can never replace a newer one.
    const save = async () => {
        if (saving) return;
        saving = true;
        let item = items.find((candidate) => candidate.wanted !== candidate.saved);
        while (item) {
            if (!await send(item)) return;
            item = items.find((candidate) => candidate.wanted !== candidate.saved);
        }
        saving = false;
        const next = afterSaving;
        afterSaving = null;
        if (next) next();
    };

    items.forEach((item) => {
        item.form.addEventListener('submit', (event) => {
            event.preventDefault();
            const step = event.submitter === item.minus ? -1 : 1;
            item.wanted = Math.min(MAX, Math.max(MIN, item.wanted + step));
            showQuantity(item);
            save();
        });
    });

    // Leaving the page waits for the last quantity, otherwise the checkout could still show the old one.
    document.addEventListener('click', (event) => {
        const link = event.target.closest('a[href]');
        if (!saving || !link || event.defaultPrevented || event.button !== 0
            || event.ctrlKey || event.metaKey || event.shiftKey) return;
        event.preventDefault();
        afterSaving = () => window.location.assign(link.getAttribute('href'));
    });
    document.addEventListener('submit', (event) => {
        if (!saving || event.defaultPrevented) return;
        event.preventDefault();
        const form = event.target;
        afterSaving = () => HTMLFormElement.prototype.submit.call(form);
    });
}
